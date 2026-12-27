# Testing

What was checked for 2.0.0, how, and what only a car can show. **Nothing here was tested on an AC8257 stereo or with an iPhone yet.**

## In the car: what still has to be proven

Do these in order, parked. Keep CarLink installed but disabled, so you can go back at any time.

| # | Do this | Good | If not |
|---|---|---|---|
| 1 | Run `scripts/check-headunit.sh <stereo's IP>` from a computer | "The Apple chip is there" | Stop here and [open an issue](https://github.com/Usman9374/CarPlay/issues) with `headunit-report.txt` |
| 2 | Open CarPlay › Settings › Connection › Apple chip; tap *Allow access* if offered | "Found the chip on /dev/i2c-6" | Note what it says |
| 3 | Pair the iPhone in setup and connect | The CarPlay picture appears | Diagnostics › Share log |
| 4 | Look at the dock | It is on the **right** | Settings › Car › Driving side, connect again |
| 5 | Play music, then have someone call you; answer on the screen | You hear them and they hear you, without touching the audio list | Share log: look for `car Bluetooth calls` |
| 6 | End the call | Music goes on through CarPlay | Share log |
| 7 | Make a call from CarPlay, then use Siri | Both use the car's microphone and speakers | Settings › Sound |
| 8 | Disconnect CarPlay, wait 30 s | The stereo's own Bluetooth calls work again | Settings › Sound › switch *Keep calls in CarPlay* off |
| 9 | Turn the ignition off for 2 minutes, then on. Touch nothing | The app opens and CarPlay connects | Share log: look for `wake broadcast` |
| 10 | The same after a few hours, and after a full restart of the stereo | As 9 | As 9 |
| 11 | Walk away with the iPhone and come back | It connects again | Share log |

