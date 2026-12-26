# Runs as root. Expects APP (the app pid) and FLAG (runs while this file exists).
exec >/dev/null 2>&1
OLD=$(sed -n 's/^0:://p' /proc/$APP/cgroup)

parent() { sed -n 's/^PPid:[[:space:]]*//p' /proc/$1/status; }

# Leave the group Android can freeze or throttle, and join the foreground CPU groups.
boost() {
    echo $1 > /sys/fs/cgroup/cgroup.procs
    echo $1 > /dev/cpuset/top-app/cgroup.procs
    echo $1 > /dev/cpuctl/top-app/cgroup.procs
}

while [ -f "$FLAG" ] && [ -d /proc/$APP ]; do
    boost $APP
    for p in $(pidof libarmcoind.so libarmminer.so); do
        [ "$(parent $p)" = "$APP" ] && boost $p
    done
    sleep 5
done

if [ -d /proc/$APP ]; then
    # turned off or mining stopped: put the app back
    echo $APP > /sys/fs/cgroup$OLD/cgroup.procs
else
    # the app was killed: processes moved out of its group would be left running
    for p in $(pidof libarmcoind.so libarmminer.so); do
        tr '\0' ' ' < /proc/$(parent $p)/cmdline | grep -q id.kor.armax || kill $p
    done
fi
