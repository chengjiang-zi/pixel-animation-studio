#!/usr/bin/env bash
# Fallback for environments with Java 21 but no working Maven/JDK compiler.
# Populate .local-deps with the official versions documented in docs/runtime-verification.md.
set -euo pipefail
cd "$(dirname "$0")/.."
out=backend/target/direct-test
mkdir -p "$out/main" "$out/tests"
CP=$(printf '%s:' .local-deps/*.jar)
java -jar .local-deps/ecj-3.41.0.jar -21 -parameters -proc:none -classpath "$CP" -d "$out/main" $(find backend/src/main/java -name '*.java')
java -jar .local-deps/ecj-3.41.0.jar -21 -parameters -proc:none -classpath "$out/main:$CP" -d "$out/tests" $(find backend/src/test/java -name '*.java')
java -javaagent:.local-deps/mockito-core-5.17.0.jar -javaagent:.local-deps/jacoco-agent.jar=destfile="$out/coverage.exec",append=false -cp "$out/main:$out/tests:backend/src/main/resources:.local-deps/*" org.junit.platform.console.ConsoleLauncher execute --scan-classpath="$out/tests" --fail-if-no-tests | tee "$out/test.log"
java -jar .local-deps/jacoco-cli.jar report "$out/coverage.exec" --classfiles "$out/main" --sourcefiles backend/src/main/java --xml "$out/coverage.xml" --html "$out/html"
python3 - "$out/coverage.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
missed = covered = 0
for cls in ET.parse(sys.argv[1]).findall('.//class'):
    if cls.get('name').endswith('Service'):
        counter = cls.find("counter[@type='LINE']")
        m, c = int(counter.get('missed')), int(counter.get('covered'))
        missed += m
        covered += c
        print(f"{cls.get('name')}: {c}/{c+m} lines")
if covered+missed == 0:
    raise SystemExit("No service lines found")
ratio = covered/(covered+missed)
print(f"Service LINE coverage: {covered}/{covered+missed} = {ratio:.2%}")
if ratio < .60:
    raise SystemExit("Coverage below 60%")
PY
