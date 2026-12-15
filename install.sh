#!/usr/bin/env bash
set -e
mkdir -p .agent/rules .agent/workflows
cp -R agent/rules/* .agent/rules/
cp -R agent/workflows/* .agent/workflows/
echo "Installed VakEdit rules and workflows into .agent/ successfully."
