# Vespian

Vespian is an experimental Android app that uses your recent sleep history to estimate when you might fall asleep. It can import sleep records from Health Connect and show the model’s estimate next to your recent nights. I started it to explore what delayed sleep timing looks like in the data my wearable actually records.

The forecast hasn’t been validated on real nights. Treat it as a rough estimate, not as guidance for health or medication decisions.

## Try it on your phone

You’ll need Android 10 or later. For automatic import, you also need a wearable app that writes sleep records to Health Connect. The original setup was a Xiaomi Smart Band 9 Active, Mi Fitness, and a realme GT Neo 5. Other wearables may report fewer sleep stages or little overnight heart-rate data, and some only sync when you open their app.

1. Open a successful [Build APK run](https://github.com/d1d2dopamine/vespian/actions/workflows/build.yml) for the commit you want. If it has a `vespian-apk` artifact, download and unzip it, then open `app-release.apk` on your phone. There’s no published GitHub release. The [build for `ff8fe97`](https://github.com/d1d2dopamine/vespian/actions/runs/38274900751) did not produce an APK; if your commit has no artifact, see **Build from source** below.
2. Open Vespian, grant the Health Connect read permissions you want to use, then run **Settings → Self-test**. It shows what your phone and wearable actually provide.
3. Sync a recorded night and check History. If no nights are recorded, you can still log and browse data, but Vespian won’t show a personal forecast.

The interface is available in English and Russian. Choose a language in Settings or use your system default.

## Data and forecasts

- Health Connect can supply sleep sessions and stages, heart rate, and blood oxygen (SpO₂). The app imports SpO₂ but the model doesn’t use it yet. The phone’s light sensor can record ambient light when available.
- The forecast runs on your phone. It uses a two-process sleep model and a particle filter to estimate a window, not a guaranteed time. The displayed confidence is not a validated probability. Forecast scoring and calibration are currently disabled pending a protocol decision and better session records.
- Vespian stores sleep history locally and doesn’t require an account or a hosted Vespian server. The optional bot sends prompts and forecast messages through Telegram; you can leave it off and use phone notifications. Android automatic backup includes interface preferences, not sleep databases or bot credentials.

## Build from source

The project doesn’t include a Gradle wrapper. With JDK 17, Gradle 8.13 and Android SDK 35 installed, run these from the repository root:

```sh
gradle testReleaseUnitTest --no-daemon
gradle assembleRelease --no-daemon
```

The [build workflow](.github/workflows/build.yml) runs static checks and unit tests before packaging the release APK. If you’re adapting Vespian to another wearable, start with [HealthRepo.kt](app/src/main/java/dev/vespian/health/HealthRepo.kt) and [SelfTest.kt](app/src/main/java/dev/vespian/diag/SelfTest.kt).

The repair notes record individual source and JVM checks. They don’t establish that builds, restores, widgets, or forecasts work on your phone. Use the [beta checklist](docs/BETA.md) before sharing a build.

<details>
<summary>Repair notes and test evidence</summary>

1. [Particle resampling and summaries](docs/STAGE1.md)
2. [Forecast timestamps and disabled evaluation](docs/STAGE2.md)
3. [Freshness of imported nights](docs/STAGE3.md)
4. [Encrypted storage and backups](docs/STAGE4.md)
5. [Loading and retry states](docs/STAGE5.md)
6. [Forecast behavior before the first night](docs/STAGE6.md)
7. [Widget lifecycle](docs/STAGE7.md)

Russian notes: [1](docs/STAGE1-RU.txt), [2](docs/STAGE2-RU.txt), [3](docs/STAGE3-RU.txt), [4](docs/STAGE4-RU.txt), [5](docs/STAGE5-RU.txt), [6](docs/STAGE6-RU.txt), [7](docs/STAGE7-RU.txt).

</details>

## Contributing

Start with [the project guide](AGENTS.md) for the source map and quick checks.

## License

[GNU General Public License, version 3 or later](LICENSE). Vespian is a hobby project, not a medical device.

```
Copyright (C) Vespian contributors

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
PARTICULAR PURPOSE. See the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with
this program. If not, see <https://www.gnu.org/licenses/>.
```
