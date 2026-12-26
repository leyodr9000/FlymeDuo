$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$out = Join-Path $root 'work/nr-decision'
New-Item -ItemType Directory -Force $out | Out-Null
$source = Join-Path $root 'app/src/main/java/io/github/yixing233/hyperduo/NrDecision.java'
& javac -encoding UTF-8 -d $out $source (Join-Path $PSScriptRoot 'NrDecisionTest.java')
if ($LASTEXITCODE) { throw 'NR test compilation failed' }
& java -cp $out io.github.yixing233.hyperduo.NrDecisionTest
if ($LASTEXITCODE) { throw 'NR test failed' }
