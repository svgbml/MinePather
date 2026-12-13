# Route memory stores positions and biases the search; it never replays

A remembered route keeps only the positions the player actually stood on, split into sections. A later goto uses it by making those blocks cheaper in the guide map, so the search prefers the old way but plans and physics-checks every jump fresh. We decided against storing the tick inputs and replaying them, because a replay breaks as soon as the start is 0.1 blocks off or a block has changed, and roofs and squares are big enough that a new goal is rarely in the same spot as the old one. Positions also let one section serve many goals: the same climb up a tree can lead onto several buildings.

## Consequences

- The saved file format holds positions and section kinds, not inputs. Adding replay later means a new format.
- A remembered route can never make a goto fail that would have worked without it: at worst the search ignores the bias.
