# Lab log

Success rates from `course run --trials N` and `Lab ... --trials N`. The runs are in a file per month (listed below), newest at the bottom; this file adds them up. Each attempt starts up to 0.15 blocks from the given spot along x and z; the planner's budget counts CPU time, so runs side by side get the same search.

<!-- totals: rebuilt from the month files in lab-log/ after every run -->
## Totals

Every logged run added up (station and map runs alike, controls left out), per code version, newest first.

| code version | runs | jumps attempted | jumps made | % success rate |
|---|---:|---:|---:|---:|
| b7b82bd (newest) | 1 | 555 | 555 | 100% |
| d38b2d3 | 1 | 2220 | 2220 | 100% |
| 7c24780+changes | 2 | 130 | 128 | 98% |
| e029f13+changes | 1 | 1060 | 1059 | 100% |
| e02360f+changes | 1 | 1060 | 1059 | 100% |
| fd357d7+changes | 8 | 2590 | 2539 | 98% |
| 0a7bc34+changes | 1 | 2120 | 2104 | 99% |
| e115849+changes | 2 | 207383 | 206490 | 100% |
| e115849 | 1 | 196715 | 194239 | 99% |
| e268828+changes | 1 | 1060 | 1053 | 99% |
| 2f8673b+changes | 17 | 40473 | 39892 | 99% |
| e386249+changes | 17 | 51230 | 50604 | 99% |
| 29cf533+changes | 2 | 9820 | 9720 | 99% |
| c31c856+changes | 16 | 37944 | 37219 | 98% |
| 749ee60+changes | 30 | 28727 | 27272 | 95% |
| **all versions** | 101 | 583087 | 576153 | 99% |

## Runs by month

Each run's table, oldest first:

- [2026-12](lab-log/2026-12.md): 103 runs
<!-- end of totals -->
