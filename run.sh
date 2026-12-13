#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
mkdir -p build/classes
javac -encoding UTF-8 -cp 'lib/*' -d build/classes src/main/java/al/grupi11/cloudsim/*.java
if [ "${1:-demo}" = test ]; then
  java -cp 'build/classes:lib/*' al.grupi11.cloudsim.SelfTest
elif [ "${1:-demo}" = interface ]; then
  java -Xmx2g -cp 'build/classes:lib/*' al.grupi11.cloudsim.DashboardServer
else
  java -Xmx2g -cp 'build/classes:lib/*' al.grupi11.cloudsim.ExperimentRunner "$@"
fi
