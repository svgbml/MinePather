# Lab log

Success rates from `course run --trials N` and `Lab ... --trials N`, newest at the bottom. Each attempt starts up to 0.15 blocks from the given spot along x and z; the planner's budget counts CPU time, so runs side by side get the same search.

<!-- totals: rebuilt from the entries below after every run -->
## Totals

Every logged run added up (station and map runs alike, controls left out), per code version, newest first.

| code version | runs | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|---:|
| e115849+changes (newest) | 2 | 207383 | 206490 | 100% |
| e115849 | 1 | 196715 | 194239 | 99% |
| e268828+changes | 1 | 1060 | 1053 | 99% |
| 2f8673b+changes | 17 | 40473 | 39892 | 99% |
| e386249+changes | 17 | 51230 | 50604 | 99% |
| 29cf533+changes | 2 | 9820 | 9720 | 99% |
| c31c856+changes | 16 | 37944 | 37219 | 98% |
| 749ee60+changes | 30 | 28727 | 27272 | 95% |
| **all versions** | 86 | 573352 | 566489 | 99% |
<!-- end of totals -->

## 2026-12-11 17:52, jump course, 10 attempts per jump, budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 07-5b | 10 | 0 | 0% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 0 | 0% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 1 | 10% |
| 23-neo-1 | 10 | 0 | 0% |
| 24-neo-2 | 10 | 0 | 0% |
| 25-neo-3 | 10 | 0 | 0% |
| 26-neup | 10 | 0 | 0% |
| 27-pane-neo | 10 | 0 | 0% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 38-too-high | 10 | 0 | 0% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-scaffolding | 10 | 10 | 100% |
| 53-slime | 10 | 0 | 0% |
| 54-water-drop | 10 | 0 | 0% |
| 55-hay | 10 | 0 | 0% |
| 56-cobweb | 10 | 0 | 0% |
| 57-ice-5b | 10 | 0 | 0% |
| 58-blue-ice-5b | 10 | 0 | 0% |
| 59-soul-sand | 10 | 10 | 100% |
| 60-honey | 10 | 10 | 100% |
| 61-6-5 | 10 | 0 | 0% |
| 62-7-10 | 10 | 0 | 0% |
| 63-9-20 | 10 | 0 | 0% |
| 64-11-30 | 10 | 0 | 0% |
| 65-stairs-up | 10 | 10 | 100% |
| 66-backwall-3b | 10 | 10 | 100% |
| **total** | 660 | 471 | 71% |

## 2026-12-11 17:53, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik bij boekenkast | 10 | 9 | 90% |

## 2026-12-11 17:53, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik naar trap langs muur | 10 | 4 | 40% |

## 2026-12-11 17:54, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: platform naar raamplaat | 10 | 7 | 70% |

## 2026-12-11 17:54, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot ruimte 2 | 10 | 9 | 90% |

## 2026-12-11 17:54, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 2 | 10 | 0 | 0% |

## 2026-12-11 17:54, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 1 | 10 | 10 | 100% |

## 2026-12-11 17:54, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot gat ruimte 3 | 10 | 1 | 10% |

## 2026-12-11 17:55, jump course, 10 attempts per jump, budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 07-5b | 10 | 0 | 0% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 0 | 0% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 1 | 10% |
| 23-neo-1 | 10 | 0 | 0% |
| 24-neo-2 | 10 | 0 | 0% |
| 25-neo-3 | 10 | 0 | 0% |
| 26-neup | 10 | 0 | 0% |
| 27-pane-neo | 10 | 0 | 0% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 38-too-high | 10 | 0 | 0% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-scaffolding | 10 | 10 | 100% |
| 53-slime | 10 | 0 | 0% |
| 54-water-drop | 10 | 0 | 0% |
| 55-hay | 10 | 0 | 0% |
| 56-cobweb | 10 | 0 | 0% |
| 57-ice-5b | 10 | 0 | 0% |
| 58-blue-ice-5b | 10 | 0 | 0% |
| 59-soul-sand | 10 | 10 | 100% |
| 60-honey | 10 | 10 | 100% |
| 61-6-5 | 10 | 0 | 0% |
| 62-7-10 | 10 | 0 | 0% |
| 63-9-20 | 10 | 0 | 0% |
| 64-11-30 | 10 | 0 | 0% |
| 65-stairs-up | 10 | 10 | 100% |
| 66-backwall-3b | 10 | 10 | 100% |
| **total** | 660 | 471 | 71% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot gat ruimte 3 | 10 | 0 | 0% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik naar trap langs muur | 10 | 10 | 100% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 2 | 10 | 0 | 0% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik bij boekenkast | 10 | 10 | 100% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 1 | 10 | 10 | 100% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot ruimte 2 | 10 | 10 | 100% |

## 2026-12-11 17:57, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: platform naar raamplaat | 10 | 7 | 70% |

## 2026-12-11 18:01, jump course, 10 attempts per jump, budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 07-5b | 10 | 0 | 0% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 0 | 0% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 2 | 20% |
| 23-neo-1 | 10 | 0 | 0% |
| 24-neo-2 | 10 | 0 | 0% |
| 25-neo-3 | 10 | 0 | 0% |
| 26-neup | 10 | 0 | 0% |
| 27-pane-neo | 10 | 0 | 0% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 38-too-high | 10 | 0 | 0% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-scaffolding | 10 | 10 | 100% |
| 53-slime | 10 | 0 | 0% |
| 54-water-drop | 10 | 0 | 0% |
| 55-hay | 10 | 0 | 0% |
| 56-cobweb | 10 | 0 | 0% |
| 57-ice-5b | 10 | 0 | 0% |
| 58-blue-ice-5b | 10 | 0 | 0% |
| 59-soul-sand | 10 | 10 | 100% |
| 60-honey | 10 | 10 | 100% |
| 61-6-5 | 10 | 0 | 0% |
| 62-7-10 | 10 | 0 | 0% |
| 63-9-20 | 10 | 0 | 0% |
| 64-11-30 | 10 | 0 | 0% |
| 65-stairs-up | 10 | 10 | 100% |
| 66-backwall-3b | 10 | 10 | 100% |
| **total** | 660 | 472 | 72% |

## 2026-12-11 18:01, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot ruimte 2 | 10 | 10 | 100% |

## 2026-12-11 18:02, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: platform naar raamplaat | 10 | 9 | 90% |

## 2026-12-11 18:03, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 1 | 10 | 10 | 100% |

## 2026-12-11 18:03, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik bij boekenkast | 10 | 10 | 100% |

## 2026-12-11 18:03, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: ruimte 2 | 10 | 4 | 40% |

## 2026-12-11 18:03, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: valluik naar trap langs muur | 10 | 10 | 100% |

## 2026-12-11 18:03, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerst: start tot gat ruimte 3 | 10 | 3 | 30% |

## 2026-12-11 18:14, jump course, 100 attempts per jump (fewer when the first 20 all failed), budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 20 | 0 | 0% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 75 | 75% |
| 23-neo-1 | 20 | 0 | 0% |
| 24-neo-2 | 20 | 0 | 0% |
| 25-neo-3 | 20 | 0 | 0% |
| 26-neup | 20 | 0 | 0% |
| 27-pane-neo | 20 | 0 | 0% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 21 | 0 | 0% |
| 54-water-drop | 23 | 0 | 0% |
| 55-hay | 23 | 0 | 0% |
| 56-cobweb | 21 | 0 | 0% |
| 57-ice-5b | 24 | 0 | 0% |
| 58-blue-ice-5b | 24 | 0 | 0% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 20 | 0 | 0% |
| 62-7-10 | 20 | 0 | 0% |
| 63-9-20 | 20 | 0 | 0% |
| 64-11-30 | 21 | 0 | 0% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| **total** | 5737 | 5375 | 94% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 22 | 0 | fails, as it should |
| 38-too-high | 21 | 0 | fails, as it should |
| 73-trapdoor-stack | 23 | 0 | fails, as it should |

## 2026-12-11 18:19, jump course, 100 attempts per jump (fewer when the first 20 all failed), budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 40 | 40% |
| 23-neo-1 | 20 | 0 | 0% |
| 24-neo-2 | 20 | 0 | 0% |
| 25-neo-3 | 20 | 0 | 0% |
| 26-neup | 20 | 0 | 0% |
| 27-pane-neo | 20 | 0 | 0% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| **total** | 6600 | 6440 | 98% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 21 | 0 | fails, as it should |
| 38-too-high | 20 | 0 | fails, as it should |
| 73-trapdoor-stack | 22 | 0 | fails, as it should |

## 2026-12-11 18:23, jump course (hh-momentum), 100 attempts per jump, budget 2000 ms, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 22-hh-momentum | 100 | 100 | 100% |

## 2026-12-11 18:30, jump course, 100 attempts per jump (fewer when the first 20 all failed), budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 20 | 0 | 0% |
| 24-neo-2 | 20 | 0 | 0% |
| 25-neo-3 | 20 | 0 | 0% |
| 26-neup | 20 | 0 | 0% |
| 27-pane-neo | 20 | 0 | 0% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| **total** | 6600 | 6500 | 98% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 21 | 0 | fails, as it should |
| 38-too-high | 21 | 0 | fails, as it should |
| 73-trapdoor-stack | 22 | 0 | fails, as it should |

## 2026-12-11 18:51, jump course (neo), 100 attempts per jump, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| **total** | 500 | 400 | 80% |

## 2026-12-11 19:07, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 749ee60+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| **total** | 7000 | 6900 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 19:43, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: start tot eind (1 checkpoint) | 50 | 50 | 100% |

## 2026-12-11 19:46, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| **total** | 7000 | 6900 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 19:46, jump course (beam-edge), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 74-beam-edge-jump | 100 | 100 | 100% |

## 2026-12-11 20:02, jump course, 100 attempts per jump (fewer when the first 20 all failed), budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 27 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 84 | 84% |
| 76-5-1 | 20 | 0 | 0% |
| 77-4x2 | 20 | 0 | 0% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-nix-neo | 27 | 0 | 0% |
| 84-reverse-nix-neo | 20 | 0 | 0% |
| 85-winged-neo | 100 | 100 | 100% |
| 86-slab-neo | 100 | 100 | 100% |
| 87-climb-neo | 100 | 97 | 97% |
| 88-squeeze | 100 | 100 | 100% |
| 89-fence-gate | 100 | 100 | 100% |
| 90-repeater | 100 | 100 | 100% |
| 91-lily-pad | 100 | 100 | 100% |
| 92-anvil | 100 | 100 | 100% |
| 93-cauldron | 100 | 100 | 100% |
| 94-chest | 100 | 100 | 100% |
| 95-enchanting-table | 100 | 100 | 100% |
| 96-end-portal-frame | 100 | 100 | 100% |
| 97-cake | 100 | 100 | 100% |
| 98-hopper | 100 | 100 | 100% |
| 99-leaves | 100 | 100 | 100% |
| 100-azalea | 100 | 100 | 100% |
| 101-ladder-launch | 100 | 100 | 100% |
| 102-trapdoor-ladder | 100 | 100 | 100% |
| 103-slab-on-ice | 20 | 0 | 0% |
| **total** | 9534 | 9381 | 98% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 22 | 0 | fails, as it should |
| 38-too-high | 21 | 0 | fails, as it should |
| 73-trapdoor-stack | 21 | 0 | fails, as it should |

## 2026-12-11 20:08, jump course (4x2), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 77-4x2 | 100 | 100 | 100% |

## 2026-12-11 20:09, jump course (5-1), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 76-5-1 | 100 | 0 | 0% |

## 2026-12-11 20:09, jump course (slab-on-ice), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 101-slab-on-ice | 100 | 100 | 100% |

## 2026-12-11 20:09, jump course (4+0.5), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 75-4+0.5 | 100 | 84 | 84% |

## 2026-12-11 20:10, jump course (5-1), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 76-5-1 | 100 | 100 | 100% |

## 2026-12-11 20:13, jump course (4+0.5), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 75-4+0.5 | 100 | 100 | 100% |

## 2026-12-11 20:18, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 81 | 81% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9681 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 20:19, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: start tot eind (1 checkpoint) | 20 | 20 | 100% |

## 2026-12-11 20:25, jump course (neo), 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| **total** | 1000 | 900 | 90% |

## 2026-12-11 20:29, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 63 | 63% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9663 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 20:30, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: start tot eind (1 checkpoint) | 20 | 20 | 100% |

## 2026-12-11 20:32, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code c31c856+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart, box van de mod (y tot 85) | 20 | 20 | 100% |

## 2026-12-11 20:51, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 29cf533+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9700 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 20:51, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code 29cf533+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart, box van de mod (y tot 85) | 20 | 20 | 100% |

## 2026-12-11 21:12, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 0 | 0% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 0 | 0% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9600 | 98% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 21:12, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| testscen1 (checkpoint + area) | 20 | 20 | 100% |

## 2026-12-11 21:12, jump course (trapdoor-gap), 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 71-trapdoor-gap | 100 | 100 | 100% |

## 2026-12-11 21:22, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 21:22, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| testscen1 (checkpoint + area) | 20 | 20 | 100% |

## 2026-12-11 21:23, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto start tot eind (geen checkpoint, geen area) | 20 | 20 | 100% |

## 2026-12-11 21:39, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 21:39, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| testscen1 (checkpoint + area), plans ahead | 20 | 20 | 100% |

## 2026-12-11 21:40, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto, plant vooruit | 20 | 20 | 100% |

## 2026-12-11 21:50, map-20261211-162005.json, budget 2000 ms, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart met valschade | 10 | 0 | 0% |

## 2026-12-11 21:50, jump course (neo-3), 20 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 25-neo-3 | 20 | 3 | 15% |

## 2026-12-11 21:51, jump course, 10 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 10 | 100% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 10 | 100% |
| 23-neo-1 | 10 | 10 | 100% |
| 24-neo-2 | 10 | 10 | 100% |
| 25-neo-3 | 10 | 3 | 30% |
| 26-neup | 10 | 10 | 100% |
| 27-pane-neo | 10 | 10 | 100% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-scaffolding | 10 | 10 | 100% |
| 53-slime | 10 | 10 | 100% |
| 54-water-drop | 10 | 10 | 100% |
| 55-hay | 10 | 10 | 100% |
| 56-cobweb | 10 | 10 | 100% |
| 57-ice-5b | 10 | 10 | 100% |
| 58-blue-ice-5b | 10 | 10 | 100% |
| 59-soul-sand | 10 | 10 | 100% |
| 60-honey | 10 | 10 | 100% |
| 61-6-5 | 10 | 10 | 100% |
| 62-7-10 | 10 | 10 | 100% |
| 63-9-20 | 10 | 10 | 100% |
| 64-11-30 | 10 | 10 | 100% |
| 65-stairs-up | 10 | 10 | 100% |
| 66-backwall-3b | 10 | 10 | 100% |
| 67-trapdoor-strip | 10 | 10 | 100% |
| 68-strip-jump | 10 | 10 | 100% |
| 69-window-sill | 10 | 10 | 100% |
| 70-ladder-top-slab | 10 | 10 | 100% |
| 71-trapdoor-gap | 10 | 10 | 100% |
| 72-momentum-chain | 10 | 10 | 100% |
| 74-beam-edge-jump | 10 | 10 | 100% |
| 75-4+0.5 | 10 | 10 | 100% |
| 76-5-1 | 10 | 10 | 100% |
| 77-4x2 | 10 | 10 | 100% |
| 78-3x3 | 10 | 10 | 100% |
| 79-3bc | 10 | 10 | 100% |
| 80-ice-hh | 10 | 10 | 100% |
| 81-staircase-neo | 10 | 10 | 100% |
| 82-gap-neo | 10 | 10 | 100% |
| 83-winged-neo | 10 | 10 | 100% |
| 84-slab-neo | 10 | 10 | 100% |
| 85-climb-neo | 10 | 10 | 100% |
| 86-squeeze | 10 | 10 | 100% |
| 87-fence-gate | 10 | 10 | 100% |
| 88-repeater | 10 | 10 | 100% |
| 89-lily-pad | 10 | 10 | 100% |
| 90-anvil | 10 | 10 | 100% |
| 91-cauldron | 10 | 10 | 100% |
| 92-chest | 10 | 10 | 100% |
| 93-enchanting-table | 10 | 10 | 100% |
| 94-end-portal-frame | 10 | 10 | 100% |
| 95-cake | 10 | 10 | 100% |
| 96-hopper | 10 | 10 | 100% |
| 97-leaves | 10 | 10 | 100% |
| 98-azalea | 10 | 10 | 100% |
| 99-ladder-launch | 10 | 10 | 100% |
| 100-trapdoor-ladder | 10 | 10 | 100% |
| 101-slab-on-ice | 10 | 10 | 100% |
| **total** | 980 | 973 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 10 | 0 | fails, as it should |
| 38-too-high | 10 | 0 | fails, as it should |
| 73-trapdoor-stack | 10 | 0 | fails, as it should |

## 2026-12-11 21:51, jump course, 10 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 10 | 100% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 10 | 100% |
| 23-neo-1 | 10 | 10 | 100% |
| 24-neo-2 | 10 | 10 | 100% |
| 25-neo-3 | 10 | 2 | 20% |
| 26-neup | 10 | 10 | 100% |
| 27-pane-neo | 10 | 10 | 100% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-scaffolding | 10 | 10 | 100% |
| 53-slime | 10 | 10 | 100% |
| 54-water-drop | 10 | 10 | 100% |
| 55-hay | 10 | 10 | 100% |
| 56-cobweb | 10 | 10 | 100% |
| 57-ice-5b | 10 | 10 | 100% |
| 58-blue-ice-5b | 10 | 10 | 100% |
| 59-soul-sand | 10 | 10 | 100% |
| 60-honey | 10 | 10 | 100% |
| 61-6-5 | 10 | 10 | 100% |
| 62-7-10 | 10 | 10 | 100% |
| 63-9-20 | 10 | 10 | 100% |
| 64-11-30 | 10 | 10 | 100% |
| 65-stairs-up | 10 | 10 | 100% |
| 66-backwall-3b | 10 | 10 | 100% |
| 67-trapdoor-strip | 10 | 10 | 100% |
| 68-strip-jump | 10 | 10 | 100% |
| 69-window-sill | 10 | 10 | 100% |
| 70-ladder-top-slab | 10 | 10 | 100% |
| 71-trapdoor-gap | 10 | 10 | 100% |
| 72-momentum-chain | 10 | 10 | 100% |
| 74-beam-edge-jump | 10 | 10 | 100% |
| 75-4+0.5 | 10 | 10 | 100% |
| 76-5-1 | 10 | 10 | 100% |
| 77-4x2 | 10 | 10 | 100% |
| 78-3x3 | 10 | 10 | 100% |
| 79-3bc | 10 | 10 | 100% |
| 80-ice-hh | 10 | 10 | 100% |
| 81-staircase-neo | 10 | 10 | 100% |
| 82-gap-neo | 10 | 10 | 100% |
| 83-winged-neo | 10 | 10 | 100% |
| 84-slab-neo | 10 | 10 | 100% |
| 85-climb-neo | 10 | 10 | 100% |
| 86-squeeze | 10 | 10 | 100% |
| 87-fence-gate | 10 | 10 | 100% |
| 88-repeater | 10 | 10 | 100% |
| 89-lily-pad | 10 | 10 | 100% |
| 90-anvil | 10 | 10 | 100% |
| 91-cauldron | 10 | 10 | 100% |
| 92-chest | 10 | 10 | 100% |
| 93-enchanting-table | 10 | 10 | 100% |
| 94-end-portal-frame | 10 | 10 | 100% |
| 95-cake | 10 | 10 | 100% |
| 96-hopper | 10 | 10 | 100% |
| 97-leaves | 10 | 10 | 100% |
| 98-azalea | 10 | 10 | 100% |
| 99-ladder-launch | 10 | 10 | 100% |
| 100-trapdoor-ladder | 10 | 10 | 100% |
| 101-slab-on-ice | 10 | 10 | 100% |
| **total** | 980 | 972 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 10 | 0 | fails, as it should |
| 38-too-high | 10 | 0 | fails, as it should |
| 73-trapdoor-stack | 10 | 0 | fails, as it should |

## 2026-12-11 21:53, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| testscen1 (checkpoint + area), all changes | 20 | 20 | 100% |

## 2026-12-11 21:53, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto, alle wijzigingen | 20 | 20 | 100% |

## 2026-12-11 21:55, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 21:57, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e386249+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 22:02, jump course (neo-3), 50 attempts per jump, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 25-neo-3 | 50 | 4 | 8% |

## 2026-12-11 22:02, jump course (neo-3), 30 attempts per jump, budget 4000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 25-neo-3 | 30 | 3 | 10% |

## 2026-12-11 22:03, jump course (neo-3), 30 attempts per jump, budget 10000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 25-neo-3 | 30 | 3 | 10% |

## 2026-12-11 22:06, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 22:06, map-20261211-162005.json, budget 2000 ms, fall damage ignored, 1 checkpoint(s), code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| testscen1, ban on exhausted search | 20 | 20 | 100% |

## 2026-12-11 22:06, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto, ban bij uitgeputte zoektocht | 20 | 20 | 100% |

## 2026-12-11 22:46, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 4 | 4% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9704 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 22:46, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto, slime, hoogte 128, ban opheffen | 20 | 20 | 100% |

## 2026-12-11 22:48, Ascend (64 stages), every stage once, --fall-damage 10, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| stage 1 | 1 | 1 | 100% |
| stage 2 | 1 | 1 | 100% |
| stage 3 | 1 | 1 | 100% |
| stage 4 | 1 | 1 | 100% |
| stage 5 | 1 | 1 | 100% |
| stage 6 | 1 | 1 | 100% |
| stage 7 | 1 | 1 | 100% |
| stage 8 | 1 | 1 | 100% |
| stage 9 | 1 | 1 | 100% |
| stage 10 | 1 | 1 | 100% |
| stage 11 | 1 | 1 | 100% |
| stage 12 | 1 | 1 | 100% |
| stage 13 | 1 | 1 | 100% |
| stage 14 | 1 | 1 | 100% |
| stage 15 | 1 | 1 | 100% |
| stage 16 | 1 | 1 | 100% |
| stage 17 | 1 | 1 | 100% |
| stage 18 | 1 | 0 | 0% |
| stage 19 | 1 | 1 | 100% |
| stage 20 | 1 | 1 | 100% |
| stage 21 | 1 | 1 | 100% |
| stage 22 | 1 | 1 | 100% |
| stage 23 | 1 | 1 | 100% |
| stage 24 | 1 | 1 | 100% |
| stage 25 | 1 | 1 | 100% |
| stage 26 | 1 | 1 | 100% |
| stage 27 | 1 | 1 | 100% |
| stage 28 | 1 | 1 | 100% |
| stage 29 | 1 | 0 | 0% |
| stage 30 | 1 | 1 | 100% |
| stage 31 | 1 | 1 | 100% |
| stage 32 | 1 | 0 | 0% |
| stage 33 | 1 | 1 | 100% |
| stage 34 | 1 | 1 | 100% |
| stage 35 | 1 | 1 | 100% |
| stage 36 | 1 | 1 | 100% |
| stage 37 | 1 | 1 | 100% |
| stage 38 | 1 | 0 | 0% |
| stage 39 | 1 | 1 | 100% |
| stage 40 | 1 | 0 | 0% |
| stage 41 | 1 | 1 | 100% |
| stage 42 | 1 | 0 | 0% |
| stage 43 | 1 | 1 | 100% |
| stage 44 | 1 | 1 | 100% |
| stage 45 | 1 | 1 | 100% |
| stage 46 | 1 | 1 | 100% |
| stage 47 | 1 | 1 | 100% |
| stage 48 | 1 | 1 | 100% |
| stage 49 | 1 | 1 | 100% |
| stage 50 | 1 | 1 | 100% |
| stage 51 | 1 | 1 | 100% |
| stage 52 | 1 | 1 | 100% |
| stage 53 | 1 | 0 | 0% |
| stage 54 | 1 | 1 | 100% |
| stage 55 | 1 | 1 | 100% |
| stage 56 | 1 | 1 | 100% |
| stage 57 | 1 | 1 | 100% |
| stage 58 | 1 | 1 | 100% |
| stage 59 | 1 | 0 | 0% |
| stage 60 | 1 | 1 | 100% |
| stage 61 | 1 | 1 | 100% |
| stage 62 | 1 | 1 | 100% |
| stage 63 | 1 | 1 | 100% |
| stage 64 | 1 | 1 | 100% |
| **total** | 64 | 56 | 88% |

## 2026-12-11 22:49, Doomsday Parkour (25 stages), every stage once, --fall-damage 10, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| stage 1 | 1 | 1 | 100% |
| stage 2 | 1 | 0 | 0% |
| stage 3 | 1 | 0 | 0% |
| stage 4 | 1 | 0 | 0% |
| stage 5 | 1 | 1 | 100% |
| stage 6 | 1 | 1 | 100% |
| stage 7 | 1 | 1 | 100% |
| stage 8 | 1 | 1 | 100% |
| stage 9 | 1 | 0 | 0% |
| stage 10 | 1 | 0 | 0% |
| stage 11 | 1 | 0 | 0% |
| stage 12 | 1 | 1 | 100% |
| stage 13 | 1 | 0 | 0% |
| stage 14 | 1 | 0 | 0% |
| stage 15 | 1 | 0 | 0% |
| stage 16 | 1 | 0 | 0% |
| stage 17 | 1 | 0 | 0% |
| stage 18 | 1 | 1 | 100% |
| stage 19 | 1 | 0 | 0% |
| stage 20 | 1 | 0 | 0% |
| stage 21 | 1 | 0 | 0% |
| stage 22 | 1 | 0 | 0% |
| stage 23 | 1 | 0 | 0% |
| stage 24 | 1 | 0 | 0% |
| stage 25 | 1 | 1 | 100% |
| **total** | 25 | 8 | 32% |

## 2026-12-11 23:00, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 8 | 8% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-scaffolding | 100 | 100 | 100% |
| 53-slime | 100 | 100 | 100% |
| 54-water-drop | 100 | 100 | 100% |
| 55-hay | 100 | 100 | 100% |
| 56-cobweb | 100 | 100 | 100% |
| 57-ice-5b | 100 | 100 | 100% |
| 58-blue-ice-5b | 100 | 100 | 100% |
| 59-soul-sand | 100 | 100 | 100% |
| 60-honey | 100 | 100 | 100% |
| 61-6-5 | 100 | 100 | 100% |
| 62-7-10 | 100 | 100 | 100% |
| 63-9-20 | 100 | 100 | 100% |
| 64-11-30 | 100 | 100 | 100% |
| 65-stairs-up | 100 | 100 | 100% |
| 66-backwall-3b | 100 | 100 | 100% |
| 67-trapdoor-strip | 100 | 100 | 100% |
| 68-strip-jump | 100 | 100 | 100% |
| 69-window-sill | 100 | 100 | 100% |
| 70-ladder-top-slab | 100 | 100 | 100% |
| 71-trapdoor-gap | 100 | 100 | 100% |
| 72-momentum-chain | 100 | 100 | 100% |
| 74-beam-edge-jump | 100 | 100 | 100% |
| 75-4+0.5 | 100 | 100 | 100% |
| 76-5-1 | 100 | 100 | 100% |
| 77-4x2 | 100 | 100 | 100% |
| 78-3x3 | 100 | 100 | 100% |
| 79-3bc | 100 | 100 | 100% |
| 80-ice-hh | 100 | 100 | 100% |
| 81-staircase-neo | 100 | 100 | 100% |
| 82-gap-neo | 100 | 100 | 100% |
| 83-winged-neo | 100 | 100 | 100% |
| 84-slab-neo | 100 | 100 | 100% |
| 85-climb-neo | 100 | 100 | 100% |
| 86-squeeze | 100 | 100 | 100% |
| 87-fence-gate | 100 | 100 | 100% |
| 88-repeater | 100 | 100 | 100% |
| 89-lily-pad | 100 | 100 | 100% |
| 90-anvil | 100 | 100 | 100% |
| 91-cauldron | 100 | 100 | 100% |
| 92-chest | 100 | 100 | 100% |
| 93-enchanting-table | 100 | 100 | 100% |
| 94-end-portal-frame | 100 | 100 | 100% |
| 95-cake | 100 | 100 | 100% |
| 96-hopper | 100 | 100 | 100% |
| 97-leaves | 100 | 100 | 100% |
| 98-azalea | 100 | 100 | 100% |
| 99-ladder-launch | 100 | 100 | 100% |
| 100-trapdoor-ladder | 100 | 100 | 100% |
| 101-slab-on-ice | 100 | 100 | 100% |
| **total** | 9800 | 9708 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 73-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-11 23:00, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| kerstkaart: gewone goto, draaikosten 2 | 20 | 20 | 100% |

## 2026-12-11 23:01, Parkour Limbo (100 levels), every stage once, --fall-damage 10, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| stage 1 | 1 | 1 | 100% |
| stage 2 | 1 | 1 | 100% |
| stage 3 | 1 | 1 | 100% |
| stage 4 | 1 | 0 | 0% |
| stage 5 | 1 | 0 | 0% |
| stage 6 | 1 | 0 | 0% |
| stage 7 | 1 | 0 | 0% |
| stage 11 | 1 | 0 | 0% |
| stage 12 | 1 | 0 | 0% |
| stage 13 | 1 | 0 | 0% |
| stage 14 | 1 | 0 | 0% |
| stage 15 | 1 | 1 | 100% |
| stage 16 | 1 | 1 | 100% |
| stage 17 | 1 | 0 | 0% |
| stage 18 | 1 | 1 | 100% |
| stage 19 | 1 | 1 | 100% |
| stage 22 | 1 | 0 | 0% |
| stage 23 | 1 | 0 | 0% |
| stage 24 | 1 | 0 | 0% |
| stage 25 | 1 | 0 | 0% |
| stage 26 | 1 | 0 | 0% |
| stage 27 | 1 | 0 | 0% |
| stage 28 | 1 | 0 | 0% |
| stage 29 | 1 | 0 | 0% |
| stage 30 | 1 | 0 | 0% |
| stage 31 | 1 | 0 | 0% |
| stage 32 | 1 | 0 | 0% |
| stage 33 | 1 | 0 | 0% |
| stage 34 | 1 | 0 | 0% |
| stage 35 | 1 | 0 | 0% |
| stage 36 | 1 | 1 | 100% |
| stage 37 | 1 | 1 | 100% |
| stage 38 | 1 | 1 | 100% |
| stage 39 | 1 | 0 | 0% |
| stage 40 | 1 | 0 | 0% |
| stage 41 | 1 | 0 | 0% |
| stage 42 | 1 | 1 | 100% |
| stage 43 | 1 | 0 | 0% |
| stage 44 | 1 | 1 | 100% |
| stage 45 | 1 | 0 | 0% |
| stage 46 | 1 | 0 | 0% |
| stage 47 | 1 | 0 | 0% |
| stage 48 | 1 | 0 | 0% |
| stage 51 | 1 | 1 | 100% |
| stage 52 | 1 | 1 | 100% |
| stage 53 | 1 | 1 | 100% |
| stage 54 | 1 | 0 | 0% |
| stage 55 | 1 | 0 | 0% |
| stage 56 | 1 | 1 | 100% |
| stage 57 | 1 | 0 | 0% |
| stage 58 | 1 | 0 | 0% |
| stage 59 | 1 | 0 | 0% |
| stage 60 | 1 | 0 | 0% |
| stage 61 | 1 | 0 | 0% |
| stage 62 | 1 | 0 | 0% |
| stage 63 | 1 | 0 | 0% |
| stage 64 | 1 | 0 | 0% |
| stage 65 | 1 | 0 | 0% |
| stage 66 | 1 | 0 | 0% |
| stage 67 | 1 | 0 | 0% |
| stage 68 | 1 | 0 | 0% |
| stage 69 | 1 | 0 | 0% |
| stage 72 | 1 | 0 | 0% |
| stage 73 | 1 | 0 | 0% |
| stage 74 | 1 | 0 | 0% |
| stage 75 | 1 | 0 | 0% |
| stage 76 | 1 | 0 | 0% |
| stage 77 | 1 | 0 | 0% |
| stage 78 | 1 | 0 | 0% |
| stage 79 | 1 | 0 | 0% |
| stage 80 | 1 | 1 | 100% |
| stage 81 | 1 | 0 | 0% |
| stage 84 | 1 | 0 | 0% |
| stage 85 | 1 | 1 | 100% |
| stage 86 | 1 | 0 | 0% |
| stage 87 | 1 | 0 | 0% |
| stage 88 | 1 | 0 | 0% |
| stage 89 | 1 | 0 | 0% |
| stage 90 | 1 | 0 | 0% |
| stage 91 | 1 | 0 | 0% |
| stage 92 | 1 | 0 | 0% |
| stage 93 | 1 | 1 | 100% |
| stage 94 | 1 | 0 | 0% |
| stage 95 | 1 | 0 | 0% |
| stage 96 | 1 | 1 | 100% |
| stage 97 | 1 | 0 | 0% |
| stage 98 | 1 | 0 | 0% |
| stage 99 | 1 | 0 | 0% |
| **total** | 88 | 20 | 23% |

## 2026-12-11 23:47, map-20261211-162005.json, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| Christmas map, after map triggers, slime and water drops | 20 | 20 | 100% |

## 2026-12-11 23:51, Ascend (64 stages), every stage once, --fall-damage 10, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| stage 1 | 1 | 1 | 100% |
| stage 2 | 1 | 1 | 100% |
| stage 3 | 1 | 1 | 100% |
| stage 4 | 1 | 1 | 100% |
| stage 5 | 1 | 1 | 100% |
| stage 6 | 1 | 1 | 100% |
| stage 7 | 1 | 1 | 100% |
| stage 8 | 1 | 1 | 100% |
| stage 9 | 1 | 1 | 100% |
| stage 10 | 1 | 1 | 100% |
| stage 11 | 1 | 1 | 100% |
| stage 12 | 1 | 1 | 100% |
| stage 13 | 1 | 1 | 100% |
| stage 14 | 1 | 1 | 100% |
| stage 15 | 1 | 1 | 100% |
| stage 16 | 1 | 1 | 100% |
| stage 17 | 1 | 1 | 100% |
| stage 18 | 1 | 1 | 100% |
| stage 19 | 1 | 1 | 100% |
| stage 20 | 1 | 1 | 100% |
| stage 21 | 1 | 1 | 100% |
| stage 22 | 1 | 1 | 100% |
| stage 23 | 1 | 1 | 100% |
| stage 24 | 1 | 1 | 100% |
| stage 25 | 1 | 1 | 100% |
| stage 26 | 1 | 1 | 100% |
| stage 27 | 1 | 1 | 100% |
| stage 28 | 1 | 1 | 100% |
| stage 29 | 1 | 1 | 100% |
| stage 30 | 1 | 1 | 100% |
| stage 31 | 1 | 1 | 100% |
| stage 32 | 1 | 1 | 100% |
| stage 33 | 1 | 1 | 100% |
| stage 34 | 1 | 1 | 100% |
| stage 35 | 1 | 1 | 100% |
| stage 36 | 1 | 1 | 100% |
| stage 37 | 1 | 1 | 100% |
| stage 38 | 1 | 1 | 100% |
| stage 39 | 1 | 1 | 100% |
| stage 40 | 1 | 1 | 100% |
| stage 41 | 1 | 1 | 100% |
| stage 42 | 1 | 1 | 100% |
| stage 43 | 1 | 1 | 100% |
| stage 44 | 1 | 1 | 100% |
| stage 45 | 1 | 1 | 100% |
| stage 46 | 1 | 1 | 100% |
| stage 47 | 1 | 1 | 100% |
| stage 48 | 1 | 1 | 100% |
| stage 49 | 1 | 1 | 100% |
| stage 50 | 1 | 1 | 100% |
| stage 51 | 1 | 1 | 100% |
| stage 52 | 1 | 1 | 100% |
| stage 53 | 1 | 1 | 100% |
| stage 54 | 1 | 1 | 100% |
| stage 55 | 1 | 1 | 100% |
| stage 56 | 1 | 1 | 100% |
| stage 57 | 1 | 1 | 100% |
| stage 58 | 1 | 1 | 100% |
| stage 60 | 1 | 1 | 100% |
| stage 61 | 1 | 1 | 100% |
| stage 62 | 1 | 1 | 100% |
| stage 63 | 1 | 1 | 100% |
| stage 64 | 1 | 1 | 100% |
| **total** | 63 | 63 | 100% |

## 2026-12-11 23:53, Doomsday Parkour (25 stages), every stage once, --fall-damage 10, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| stage 1 | 1 | 1 | 100% |
| stage 2 | 1 | 0 | 0% |
| stage 5 | 1 | 1 | 100% |
| stage 6 | 1 | 1 | 100% |
| stage 7 | 1 | 1 | 100% |
| stage 8 | 1 | 1 | 100% |
| stage 9 | 1 | 1 | 100% |
| stage 10 | 1 | 1 | 100% |
| stage 11 | 1 | 0 | 0% |
| stage 12 | 1 | 0 | 0% |
| stage 13 | 1 | 0 | 0% |
| stage 14 | 1 | 0 | 0% |
| stage 15 | 1 | 0 | 0% |
| stage 16 | 1 | 0 | 0% |
| stage 17 | 1 | 1 | 100% |
| stage 18 | 1 | 1 | 100% |
| stage 19 | 1 | 0 | 0% |
| stage 20 | 1 | 1 | 100% |
| stage 21 | 1 | 0 | 0% |
| stage 22 | 1 | 1 | 100% |
| stage 23 | 1 | 1 | 100% |
| stage 24 | 1 | 0 | 0% |
| stage 25 | 1 | 0 | 0% |
| **total** | 23 | 12 | 52% |

## 2026-12-11 23:54, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code 2f8673b+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 7 | 7% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-glowstone-spiral | 100 | 100 | 100% |
| 53-scaffolding | 100 | 100 | 100% |
| 54-slime | 100 | 100 | 100% |
| 55-water-drop | 100 | 100 | 100% |
| 56-water-drop-100 | 100 | 100 | 100% |
| 57-slime-pit | 100 | 100 | 100% |
| 58-slime-long-fall | 100 | 100 | 100% |
| 59-hay | 100 | 100 | 100% |
| 60-cobweb | 100 | 100 | 100% |
| 61-ice-5b | 100 | 100 | 100% |
| 62-blue-ice-5b | 100 | 100 | 100% |
| 63-soul-sand | 100 | 100 | 100% |
| 64-honey | 100 | 100 | 100% |
| 65-6-5 | 100 | 100 | 100% |
| 66-7-10 | 100 | 100 | 100% |
| 67-9-20 | 100 | 100 | 100% |
| 68-11-30 | 100 | 100 | 100% |
| 69-stairs-up | 100 | 100 | 100% |
| 70-backwall-3b | 100 | 100 | 100% |
| 71-trapdoor-strip | 100 | 100 | 100% |
| 72-strip-jump | 100 | 100 | 100% |
| 73-window-sill | 100 | 100 | 100% |
| 74-ladder-top-slab | 100 | 100 | 100% |
| 75-trapdoor-gap | 100 | 100 | 100% |
| 76-momentum-chain | 100 | 100 | 100% |
| 78-beam-edge-jump | 100 | 100 | 100% |
| 79-4+0.5 | 100 | 100 | 100% |
| 80-5-1 | 100 | 100 | 100% |
| 81-4x2 | 100 | 100 | 100% |
| 82-3x3 | 100 | 100 | 100% |
| 83-3bc | 100 | 100 | 100% |
| 84-ice-hh | 100 | 100 | 100% |
| 85-staircase-neo | 100 | 100 | 100% |
| 86-gap-neo | 100 | 100 | 100% |
| 87-winged-neo | 100 | 100 | 100% |
| 88-slab-neo | 100 | 100 | 100% |
| 89-climb-neo | 100 | 100 | 100% |
| 90-squeeze | 100 | 100 | 100% |
| 91-fence-gate | 100 | 100 | 100% |
| 92-repeater | 100 | 100 | 100% |
| 93-lily-pad | 100 | 100 | 100% |
| 94-anvil | 100 | 100 | 100% |
| 95-cauldron | 100 | 100 | 100% |
| 96-chest | 100 | 100 | 100% |
| 97-enchanting-table | 100 | 100 | 100% |
| 98-end-portal-frame | 100 | 100 | 100% |
| 99-cake | 100 | 100 | 100% |
| 100-hopper | 100 | 100 | 100% |
| 101-leaves | 100 | 100 | 100% |
| 102-azalea | 100 | 100 | 100% |
| 103-ladder-launch | 100 | 100 | 100% |
| 104-trapdoor-ladder | 100 | 100 | 100% |
| 105-slab-on-ice | 100 | 100 | 100% |
| 106-button-teleport | 100 | 100 | 100% |
| 107-jump-boost-plate | 100 | 100 | 100% |
| 108-speed-plate | 100 | 100 | 100% |
| 109-blind-2b | 100 | 100 | 100% |
| **total** | 10600 | 10507 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 77-trapdoor-stack | 100 | 0 | fails, as it should |

## 2026-12-12 09:42, jump course, 10 attempts per jump, budget 2000 ms, fall damage ignored, code e268828+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 10 | 10 | 100% |
| 02-2b | 10 | 10 | 100% |
| 03-3b-standing | 10 | 10 | 100% |
| 04-3b | 10 | 10 | 100% |
| 05-4b | 10 | 10 | 100% |
| 06-4b-1bm | 10 | 10 | 100% |
| 08-step-up | 10 | 10 | 100% |
| 09-2+1 | 10 | 10 | 100% |
| 10-3+1 | 10 | 10 | 100% |
| 11-3+0.5 | 10 | 10 | 100% |
| 12-4-1 | 10 | 10 | 100% |
| 13-5-2 | 10 | 10 | 100% |
| 14-3x1 | 10 | 10 | 100% |
| 15-2x2 | 10 | 10 | 100% |
| 16-chain | 10 | 10 | 100% |
| 17-hh | 10 | 10 | 100% |
| 18-tdhh | 10 | 10 | 100% |
| 19-slab-ceiling | 10 | 10 | 100% |
| 20-stair-back | 10 | 10 | 100% |
| 21-stair-front | 10 | 10 | 100% |
| 22-hh-momentum | 10 | 10 | 100% |
| 23-neo-1 | 10 | 10 | 100% |
| 24-neo-2 | 10 | 10 | 100% |
| 25-neo-3 | 10 | 3 | 30% |
| 26-neup | 10 | 10 | 100% |
| 27-pane-neo | 10 | 10 | 100% |
| 28-fence-up | 10 | 10 | 100% |
| 29-fence-line | 10 | 10 | 100% |
| 30-wall | 10 | 10 | 100% |
| 31-pane | 10 | 10 | 100% |
| 32-pane-line | 10 | 10 | 100% |
| 33-bars | 10 | 10 | 100% |
| 34-chain-block | 10 | 10 | 100% |
| 35-end-rod | 10 | 10 | 100% |
| 36-trapdoor | 10 | 10 | 100% |
| 37-slab | 10 | 10 | 100% |
| 39-stairs | 10 | 10 | 100% |
| 40-carpet | 10 | 10 | 100% |
| 41-snow-4 | 10 | 10 | 100% |
| 42-snow-1 | 10 | 10 | 100% |
| 43-snow-8 | 10 | 10 | 100% |
| 44-head | 10 | 10 | 100% |
| 45-lantern | 10 | 10 | 100% |
| 46-flower-pot | 10 | 10 | 100% |
| 47-candle | 10 | 10 | 100% |
| 48-bed | 10 | 10 | 100% |
| 49-ladder-jump | 10 | 10 | 100% |
| 50-vine-jump | 10 | 10 | 100% |
| 51-ladder | 10 | 10 | 100% |
| 52-glowstone-spiral | 10 | 10 | 100% |
| 53-scaffolding | 10 | 10 | 100% |
| 54-slime | 10 | 10 | 100% |
| 55-water-drop | 10 | 10 | 100% |
| 56-water-drop-100 | 10 | 10 | 100% |
| 57-slime-pit | 10 | 10 | 100% |
| 58-slime-long-fall | 10 | 10 | 100% |
| 59-hay | 10 | 10 | 100% |
| 60-cobweb | 10 | 10 | 100% |
| 61-ice-5b | 10 | 10 | 100% |
| 62-blue-ice-5b | 10 | 10 | 100% |
| 63-soul-sand | 10 | 10 | 100% |
| 64-honey | 10 | 10 | 100% |
| 65-6-5 | 10 | 10 | 100% |
| 66-7-10 | 10 | 10 | 100% |
| 67-9-20 | 10 | 10 | 100% |
| 68-11-30 | 10 | 10 | 100% |
| 69-stairs-up | 10 | 10 | 100% |
| 70-backwall-3b | 10 | 10 | 100% |
| 71-trapdoor-strip | 10 | 10 | 100% |
| 72-strip-jump | 10 | 10 | 100% |
| 73-window-sill | 10 | 10 | 100% |
| 74-ladder-top-slab | 10 | 10 | 100% |
| 75-trapdoor-gap | 10 | 10 | 100% |
| 76-momentum-chain | 10 | 10 | 100% |
| 78-beam-edge-jump | 10 | 10 | 100% |
| 79-4+0.5 | 10 | 10 | 100% |
| 80-5-1 | 10 | 10 | 100% |
| 81-4x2 | 10 | 10 | 100% |
| 82-3x3 | 10 | 10 | 100% |
| 83-3bc | 10 | 10 | 100% |
| 84-ice-hh | 10 | 10 | 100% |
| 85-staircase-neo | 10 | 10 | 100% |
| 86-gap-neo | 10 | 10 | 100% |
| 87-winged-neo | 10 | 10 | 100% |
| 88-slab-neo | 10 | 10 | 100% |
| 89-climb-neo | 10 | 10 | 100% |
| 90-squeeze | 10 | 10 | 100% |
| 91-fence-gate | 10 | 10 | 100% |
| 92-repeater | 10 | 10 | 100% |
| 93-lily-pad | 10 | 10 | 100% |
| 94-anvil | 10 | 10 | 100% |
| 95-cauldron | 10 | 10 | 100% |
| 96-chest | 10 | 10 | 100% |
| 97-enchanting-table | 10 | 10 | 100% |
| 98-end-portal-frame | 10 | 10 | 100% |
| 99-cake | 10 | 10 | 100% |
| 100-hopper | 10 | 10 | 100% |
| 101-leaves | 10 | 10 | 100% |
| 102-azalea | 10 | 10 | 100% |
| 103-ladder-launch | 10 | 10 | 100% |
| 104-trapdoor-ladder | 10 | 10 | 100% |
| 105-slab-on-ice | 10 | 10 | 100% |
| 106-button-teleport | 10 | 10 | 100% |
| 107-jump-boost-plate | 10 | 10 | 100% |
| 108-speed-plate | 10 | 10 | 100% |
| 109-blind-2b | 10 | 10 | 100% |
| **total** | 1060 | 1053 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 10 | 0 | fails, as it should |
| 38-too-high | 10 | 0 | fails, as it should |
| 77-trapdoor-stack | 10 | 0 | fails, as it should |

## 2026-12-12 15:34, hard jump batch (seed 1), 40 attempts per jump, budget 2000 ms, fall damage ignored, code e115849

The first hard jump batch: 200,000 attempts aimed at the limits of what the planner can do. It is `HardBatch` in the core tests. It makes about 4,900 random jumps from a fixed seed and tries each from 40 start spots up to 0.15 blocks apart, the same way `course run --trials` does. The jump types are gaps at the distance limit, headhitters and other ceilings, thin landings, neos around stone, pane, bar, wall and fence walls, ice run-ups, long drops, two jumps with a turn between them, and slime bounces. It also runs the course's own stations: 400 attempts each for the hard ones, 100 for normal and 25 for easy. A jump whose first 6 attempts all fail goes to the brute-force `JumpOracle` (8 s). If the oracle proves it impossible, it stops there and stays out of the success rate. "Unknown" means no plan made it and the oracle ran out of time.

```powershell
.\gradlew.bat :core:testClasses
java -cp "core/build/classes/java/main;core/build/classes/java/test;<gson jar>" io.github.svgbml.minepather.core.lab.HardBatch 200000 40 2000 8 1 out.csv
```

Weak spots this run found: every neo landing one block up behind a fence or cobblestone wall (36 jumps, 0 of 40 each: the guide thought the landing was 1.5 up), a diagonal 4+1 onto a lily pad (0 of 40), long diagonal jumps off a one-block run-up (7 to 9 of 40), and neos around 3-block walls (6 to 7 of 40; the course's triple neo 38 of 400).

Jumps proven possible only (made at least once, or found by the oracle):

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| course stations (weighted) | 22750 | 22388 | 98% |
| gap at the limit | 27800 | 27637 | 99% |
| ceiling | 28000 | 27940 | 100% |
| thin or odd landing | 28440 | 28382 | 100% |
| neo | 27525 | 25867 | 94% |
| ice run-up | 8600 | 8564 | 100% |
| long drop | 12240 | 12101 | 99% |
| chain (two jumps, turned) | 24280 | 24280 | 100% |
| slime bounce | 17080 | 17080 | 100% |
| **total** | 196715 | 194239 | 99% |

| jump type | jumps | possible | impossible | unknown | success on possible |
|---|---:|---:|---:|---:|---:|
| course stations (weighted) | 106 | 106 | 0 | 0 | 98.41% |
| gap at the limit | 790 | 695 | 83 | 12 | 99.41% |
| ceiling | 702 | 700 | 2 | 0 | 99.79% |
| thin or odd landing | 769 | 711 | 58 | 0 | 99.80% |
| neo | 757 | 689 | 58 | 10 | 93.98% |
| ice run-up | 375 | 215 | 39 | 121 | 99.58% |
| long drop | 401 | 306 | 41 | 54 | 98.86% |
| chain (two jumps, turned) | 714 | 607 | 104 | 3 | 100.00% |
| slime bounce | 427 | 427 | 0 | 0 | 100.00% |
| **all** | 5041 | 4456 | 385 | 200 | 98.74% |

200218 attempts in all, counting the probes of jumps that turned out impossible or unknown.

## 2026-12-12 17:06, hard jump batch (seed 1), 40 attempts per jump, budget 2000 ms, fall damage ignored, code e115849+changes

The same batch (same seed, same jumps) after four changes:

- **GuideMap**: a cell's own floor now beats an edge spot on the box next to it. A fence or wall arm reaching to a landing block's side stood 0.5 above it and replaced the landing's height, so the landing looked out of reach.
- **GuideMap**: columns more than 5 blocks away now allow a landing up to 0.6 higher than the take-off, as the flat reach does. Before, they needed a drop, so a lily pad or carpet on a far diagonal was skipped.
- **Planner**: the take-off moves (sprint jump and edge jump) also try the guide's direction ±5° and ±20°. A first try that gave every move those angles slowed the search and made long neos worse, so only the take-off gets them.
- **Planner**: a neo can also turn in at tick 12, not only 3, 6 and 9, which clears a 3-block wall more often.

No jump got worse (none dropped by more than 2 points); 89 got better. The course with 100 attempts per station (next entry) made 10,526 of 10,600, the triple neo 26%, and the three controls still fail.

Jumps proven possible only (made at least once, or found by the oracle):

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| course stations (weighted) | 22750 | 22433 | 99% |
| gap at the limit | 27833 | 27723 | 100% |
| ceiling | 27960 | 27937 | 100% |
| thin or odd landing | 28600 | 28530 | 100% |
| neo | 27560 | 27334 | 99% |
| ice run-up | 8520 | 8520 | 100% |
| long drop | 12200 | 12127 | 99% |
| chain (two jumps, turned) | 24280 | 24280 | 100% |
| slime bounce | 17080 | 17080 | 100% |
| **total** | 196783 | 195964 | 100% |

| jump type | jumps | possible | impossible | unknown | success on possible |
|---|---:|---:|---:|---:|---:|
| course stations (weighted) | 106 | 106 | 0 | 0 | 98.61% |
| gap at the limit | 790 | 696 | 70 | 24 | 99.60% |
| ceiling | 701 | 699 | 2 | 0 | 99.92% |
| thin or odd landing | 766 | 715 | 46 | 5 | 99.76% |
| neo | 755 | 689 | 51 | 15 | 99.18% |
| ice run-up | 372 | 213 | 39 | 120 | 100.00% |
| long drop | 399 | 305 | 33 | 61 | 99.40% |
| chain (two jumps, turned) | 714 | 607 | 96 | 11 | 100.00% |
| slime bounce | 427 | 427 | 0 | 0 | 100.00% |
| **all** | 5030 | 4457 | 337 | 236 | 99.58% |

200211 attempts in all, counting the probes of jumps that turned out impossible or unknown.

## 2026-12-12 17:08, jump course, 100 attempts per jump, budget 2000 ms, fall damage ignored, code e115849+changes

| jump type | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|
| 01-walk-1 | 100 | 100 | 100% |
| 02-2b | 100 | 100 | 100% |
| 03-3b-standing | 100 | 100 | 100% |
| 04-3b | 100 | 100 | 100% |
| 05-4b | 100 | 100 | 100% |
| 06-4b-1bm | 100 | 100 | 100% |
| 08-step-up | 100 | 100 | 100% |
| 09-2+1 | 100 | 100 | 100% |
| 10-3+1 | 100 | 100 | 100% |
| 11-3+0.5 | 100 | 100 | 100% |
| 12-4-1 | 100 | 100 | 100% |
| 13-5-2 | 100 | 100 | 100% |
| 14-3x1 | 100 | 100 | 100% |
| 15-2x2 | 100 | 100 | 100% |
| 16-chain | 100 | 100 | 100% |
| 17-hh | 100 | 100 | 100% |
| 18-tdhh | 100 | 100 | 100% |
| 19-slab-ceiling | 100 | 100 | 100% |
| 20-stair-back | 100 | 100 | 100% |
| 21-stair-front | 100 | 100 | 100% |
| 22-hh-momentum | 100 | 100 | 100% |
| 23-neo-1 | 100 | 100 | 100% |
| 24-neo-2 | 100 | 100 | 100% |
| 25-neo-3 | 100 | 26 | 26% |
| 26-neup | 100 | 100 | 100% |
| 27-pane-neo | 100 | 100 | 100% |
| 28-fence-up | 100 | 100 | 100% |
| 29-fence-line | 100 | 100 | 100% |
| 30-wall | 100 | 100 | 100% |
| 31-pane | 100 | 100 | 100% |
| 32-pane-line | 100 | 100 | 100% |
| 33-bars | 100 | 100 | 100% |
| 34-chain-block | 100 | 100 | 100% |
| 35-end-rod | 100 | 100 | 100% |
| 36-trapdoor | 100 | 100 | 100% |
| 37-slab | 100 | 100 | 100% |
| 39-stairs | 100 | 100 | 100% |
| 40-carpet | 100 | 100 | 100% |
| 41-snow-4 | 100 | 100 | 100% |
| 42-snow-1 | 100 | 100 | 100% |
| 43-snow-8 | 100 | 100 | 100% |
| 44-head | 100 | 100 | 100% |
| 45-lantern | 100 | 100 | 100% |
| 46-flower-pot | 100 | 100 | 100% |
| 47-candle | 100 | 100 | 100% |
| 48-bed | 100 | 100 | 100% |
| 49-ladder-jump | 100 | 100 | 100% |
| 50-vine-jump | 100 | 100 | 100% |
| 51-ladder | 100 | 100 | 100% |
| 52-glowstone-spiral | 100 | 100 | 100% |
| 53-scaffolding | 100 | 100 | 100% |
| 54-slime | 100 | 100 | 100% |
| 55-water-drop | 100 | 100 | 100% |
| 56-water-drop-100 | 100 | 100 | 100% |
| 57-slime-pit | 100 | 100 | 100% |
| 58-slime-long-fall | 100 | 100 | 100% |
| 59-hay | 100 | 100 | 100% |
| 60-cobweb | 100 | 100 | 100% |
| 61-ice-5b | 100 | 100 | 100% |
| 62-blue-ice-5b | 100 | 100 | 100% |
| 63-soul-sand | 100 | 100 | 100% |
| 64-honey | 100 | 100 | 100% |
| 65-6-5 | 100 | 100 | 100% |
| 66-7-10 | 100 | 100 | 100% |
| 67-9-20 | 100 | 100 | 100% |
| 68-11-30 | 100 | 100 | 100% |
| 69-stairs-up | 100 | 100 | 100% |
| 70-backwall-3b | 100 | 100 | 100% |
| 71-trapdoor-strip | 100 | 100 | 100% |
| 72-strip-jump | 100 | 100 | 100% |
| 73-window-sill | 100 | 100 | 100% |
| 74-ladder-top-slab | 100 | 100 | 100% |
| 75-trapdoor-gap | 100 | 100 | 100% |
| 76-momentum-chain | 100 | 100 | 100% |
| 78-beam-edge-jump | 100 | 100 | 100% |
| 79-4+0.5 | 100 | 100 | 100% |
| 80-5-1 | 100 | 100 | 100% |
| 81-4x2 | 100 | 100 | 100% |
| 82-3x3 | 100 | 100 | 100% |
| 83-3bc | 100 | 100 | 100% |
| 84-ice-hh | 100 | 100 | 100% |
| 85-staircase-neo | 100 | 100 | 100% |
| 86-gap-neo | 100 | 100 | 100% |
| 87-winged-neo | 100 | 100 | 100% |
| 88-slab-neo | 100 | 100 | 100% |
| 89-climb-neo | 100 | 100 | 100% |
| 90-squeeze | 100 | 100 | 100% |
| 91-fence-gate | 100 | 100 | 100% |
| 92-repeater | 100 | 100 | 100% |
| 93-lily-pad | 100 | 100 | 100% |
| 94-anvil | 100 | 100 | 100% |
| 95-cauldron | 100 | 100 | 100% |
| 96-chest | 100 | 100 | 100% |
| 97-enchanting-table | 100 | 100 | 100% |
| 98-end-portal-frame | 100 | 100 | 100% |
| 99-cake | 100 | 100 | 100% |
| 100-hopper | 100 | 100 | 100% |
| 101-leaves | 100 | 100 | 100% |
| 102-azalea | 100 | 100 | 100% |
| 103-ladder-launch | 100 | 100 | 100% |
| 104-trapdoor-ladder | 100 | 100 | 100% |
| 105-slab-on-ice | 100 | 100 | 100% |
| 106-button-teleport | 100 | 100 | 100% |
| 107-jump-boost-plate | 100 | 100 | 100% |
| 108-speed-plate | 100 | 100 | 100% |
| 109-blind-2b | 100 | 100 | 100% |
| **total** | 10600 | 10526 | 99% |

| control (built to fail) | jumps attempted | jumps made | result |
|---|---:|---:|---|
| 07-5b | 100 | 0 | fails, as it should |
| 38-too-high | 100 | 0 | fails, as it should |
| 77-trapdoor-stack | 100 | 0 | fails, as it should |
