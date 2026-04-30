# Deploy

## Build

```bash
./gradlew shadowJar
```

Output: `build/libs/rerouter.jar`

## Install systemd units

```bash
mkdir -p ~/.config/systemd/user
cp systemd/rerouter.{service,timer} ~/.cogit pwdnfig/systemd/user/
systemctl --user daemon-reload
systemctl --user enable --now rerouter.timer
```

## Verify

```bash
systemctl --user status rerouter.timer
systemctl --user list-timers rerouter.timer
```

## Run manually

```bash
systemctl --user start rerouter.service
```

## Logs

```bash
journalctl --user -u rerouter.service
```

## Rebuild and redeploy

```bash
./gradlew shadowJar && systemctl --user restart rerouter.service
```
