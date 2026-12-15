"""Train the planner's move order from a move dump, and write it as MoveOrder.java.

The dump comes from the lab (one thread, every simulated move as a row):

    ./gradlew -p core run --args="course run --trials 3 --dump-moves moves.csv --dump-every 5"
    uv run --group train python train_order.py moves.csv [--recall 0.995] [--delta 10] [--out path/MoveOrder.java]

A row is a move the search simulated, with the features known before it (MoveLog.FEATURES) and whether it lies on
the path of the plan its search built. The model is a logistic regression per kind of move (numpy only), so a
score is P(on the path | kind, features). Stations are held out by id (5 folds): for each fold the threshold tau
keeps `--recall` of the training folds' on-path moves, and the held-out recall at that tau is what partial expansion
would keep of routes it has not seen. The final model is fitted on every station, its tau set the same way, and
written with delta (how much later, in f, the rest of a node's moves come up) to MoveOrder.java.

The partial expansion that read MoveOrder.java (PlanSettings.learnedOrder) was tried and dropped: docs/IDEAS.md,
"Ideas found while building" 31. The class it writes compiles on its own; the planner change is in git history.
"""

import argparse
import csv
import datetime
import math
import pathlib
import sys
import zlib

import numpy as np

KINDS = ["run", "jump", "edge_jump", "sneak", "air", "swim_up", "crawl", "stand", "press", "neo", "edge_neo",
         "edge_hop", "fine_jump", "boost"]
# a kind with fewer on-path moves than this is always simulated: too few to learn from
MIN_POSITIVES = 30
FOLDS = 5
L2 = 10.0

DEFAULT_OUT = (pathlib.Path(__file__).resolve().parent.parent / "core" / "src" / "main" / "java" / "io" / "github"
               / "svgbml" / "minepather" / "core" / "plan" / "MoveOrder.java")


def load(path):
    with open(path, newline="") as f:
        r = csv.reader(f)
        head = next(r)
        feats = head[8:]
        labels, kinds, pos, weight, xs = [], [], [], [], []
        for row in r:
            labels.append(row[0])
            kinds.append(KINDS.index(row[2]))
            pos.append(row[3] == "1")
            weight.append(float(row[7]))
            xs.append([float(v) for v in row[8:]])
    return (feats, np.array(labels), np.array(kinds, dtype=np.int64), np.array(pos, dtype=bool),
            np.array(weight), np.array(xs, dtype=np.float64))


def fit(x, y, w):
    """Weighted L2 logistic regression by damped Newton steps on standardized features; returns raw-scale (bias, weights)."""
    mean = np.average(x, axis=0, weights=w)
    std = np.sqrt(np.average((x - mean) ** 2, axis=0, weights=w))
    use = std > 1e-3  # a feature (nearly) constant within a kind says nothing there
    z = np.zeros_like(x)
    z[:, use] = (x[:, use] - mean[use]) / std[use]
    a = np.hstack([np.ones((len(x), 1)), z])
    reg = np.full(a.shape[1], L2)
    reg[0] = 0

    def loss(beta):
        t = a @ beta
        return np.sum(w * (np.logaddexp(0, t) - y * t)) + 0.5 * np.sum(reg * beta * beta)

    beta = np.zeros(a.shape[1])
    p0 = min(max(np.average(y, weights=w), 1e-6), 1 - 1e-6)
    beta[0] = math.log(p0 / (1 - p0))
    cur = loss(beta)
    for _ in range(100):
        p = 1 / (1 + np.exp(-(a @ beta)))
        g = a.T @ (w * (p - y)) + reg * beta
        hess = (a * (w * p * (1 - p))[:, None]).T @ a + np.diag(reg) + 1e-6 * np.eye(len(beta))
        step = np.linalg.solve(hess, g)
        t = 1.0
        while t > 1e-6:
            nxt = beta - t * step
            new = loss(nxt)
            if new <= cur:
                break
            t /= 2
        if t <= 1e-6 or cur - new < 1e-9 * max(1.0, abs(cur)):
            beta, cur = (nxt, new) if new <= cur else (beta, cur)
            break
        beta, cur = nxt, new
    wr = np.zeros(x.shape[1])
    wr[use] = beta[1:][use] / std[use]
    b = beta[0] - np.sum(wr * mean)
    return b, wr


def train(kinds, pos, weight, x):
    """A (bias, weights) per kind; a kind with too few on-path moves always scores 1 (bias 30)."""
    model = []
    for k in range(len(KINDS)):
        m = kinds == k
        if pos[m].sum() < MIN_POSITIVES or (~pos[m]).sum() == 0:
            model.append((30.0, np.zeros(x.shape[1])))
        else:
            model.append(fit(x[m], pos[m].astype(np.float64), weight[m]))
    return model


def logits(model, kinds, x):
    out = np.empty(len(x))
    for k, (b, w) in enumerate(model):
        m = kinds == k
        out[m] = b + x[m] @ w
    return out


def threshold(z, pos, recall):
    """The logit that keeps `recall` of the on-path moves (ties kept)."""
    s = np.sort(z[pos])
    return s[int(math.floor((1 - recall) * len(s)))]


def report(name, z, tau, pos, weight, kinds):
    keep = z >= tau
    rec = keep[pos].mean()
    share = np.sum(weight[keep]) / np.sum(weight)
    print(f"{name}: recall {rec:.4f} ({keep[pos].sum()} of {pos.sum()} on-path moves), "
          f"moves simulated at once {share:.3f}")
    return rec, share


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("dump")
    ap.add_argument("--recall", type=float, default=0.995, help="share of the training folds' on-path moves tau keeps")
    ap.add_argument("--delta", type=float, default=10.0, help="how much later (f, ticks) the rest of a node's moves come up")
    ap.add_argument("--out", default=str(DEFAULT_OUT))
    ap.add_argument("--no-write", action="store_true")
    a = ap.parse_args(argv)

    feats, labels, kinds, pos, weight, x = load(a.dump)
    stations = sorted(set(labels.tolist()))
    print(f"{len(x)} rows ({np.sum(weight):.0f} moves), {pos.sum()} on the path, {len(stations)} stations")
    for k, name in enumerate(KINDS):
        m = kinds == k
        if m.any():
            print(f"  {name:10s} {np.sum(weight[m]):9.0f} moves {pos[m].sum():6d} on the path")

    # held out by station id: a fold per hash of the id, so a station's moves are all in one fold
    fold = np.array([zlib.crc32(s.encode()) % FOLDS for s in labels])
    held = np.empty(len(x))
    held_tau = np.empty(len(x))
    for f in range(FOLDS):
        tr, te = fold != f, fold == f
        model = train(kinds[tr], pos[tr], weight[tr], x[tr])
        ztr = logits(model, kinds[tr], x[tr])
        tau = threshold(ztr, pos[tr], a.recall)
        held[te] = logits(model, kinds[te], x[te])
        held_tau[te] = tau
        report(f"fold {f} held out ({len(set(labels[te].tolist()))} stations)", held[te], tau, pos[te], weight[te], kinds[te])
    keep = held >= held_tau
    rec = keep[pos].mean()
    share = np.sum(weight[keep]) / np.sum(weight)
    print(f"held out, all folds: recall {rec:.4f} ({keep[pos].sum()} of {pos.sum()}), moves simulated at once {share:.3f}")
    missed = sorted(set(labels[pos & ~keep].tolist()))
    print(f"  stations with an on-path move below tau: {len(missed)}: {' '.join(missed[:30])}")
    for k, name in enumerate(KINDS):
        m = kinds == k
        if m.any() and pos[m].any():
            print(f"  {name:10s} held-out recall {keep[m & pos].mean():.4f}, simulated at once "
                  f"{np.sum(weight[m & keep]) / np.sum(weight[m]):.3f}")

    model = train(kinds, pos, weight, x)
    z = logits(model, kinds, x)
    tau = threshold(z, pos, a.recall)
    p_tau = 1 / (1 + math.exp(-max(tau, -700)))
    report("final model, training rows", z, tau, pos, weight, kinds)
    print(f"tau = {p_tau:.6g} (logit {tau:.6g}), delta = {a.delta:g}")
    if not a.no_write:
        write(pathlib.Path(a.out), feats, model, tau, a.delta, a.dump, rec, share, a.recall)
        print(f"wrote {a.out}")


def write(out, feats, model, tau, delta, dump, rec, share, target):
    rows = []
    for name, (b, w) in zip(KINDS, model):
        vals = [f"{float(v):.9g}" for v in [b, *w]]
        lines = [", ".join(vals[i:i + 8]) for i in range(0, len(vals), 8)]
        rows.append(f"            // {name}\n            {{" + ",\n             ".join(lines) + "},")
    names = [", ".join(feats[i:i + 10]) for i in range(0, len(feats), 10)]
    day = datetime.date.today().isoformat()
    text = f"""package io.github.svgbml.minepather.core.plan;

/**
 * The learned move order (PlanSettings.learnedOrder), generated by python-sim/train_order.py on {day} from a
 * dump of {pathlib.Path(dump).name}: a logistic regression per kind of move over the features known before it
 * (MoveLog.FEATURES), scoring how likely the move is to lie on the plan's path. Stations held out by id, the moves
 * kept at TAU were {rec:.4f} of those on the path ({share:.3f} of all moves simulated at once); TAU keeps {target} of
 * the training rows'. Don't edit by hand: train again.
 */
final class MoveOrder {{
    private MoveOrder() {{
    }}

    /** A move whose logit is at least this (a probability of {1 / (1 + math.exp(-max(tau, -700))):.6g}) is simulated at once. */
    static final double TAU = {float(tau)!r};
    /** How much later in f (ticks) the rest of a node's moves come up. */
    static final double DELTA = {float(delta)!r};

    /**
     * Per kind (MoveLog.Kind order): the bias, then a weight per feature:
     * {(chr(10) + "     * ").join(names)}.
     */
    static final double[][] W = {{
{chr(10).join(rows)}
    }};

    /** Whether move kind k with features x is simulated at once. */
    static boolean now(MoveLog.Kind k, double[] x) {{
        double[] w = W[k.ordinal()];
        double z = w[0];
        for (int i = 0; i < x.length; i++) z += w[i + 1] * x[i];
        return z >= TAU;
    }}
}}
"""
    out.write_text(text)


if __name__ == "__main__":
    main(sys.argv[1:])
