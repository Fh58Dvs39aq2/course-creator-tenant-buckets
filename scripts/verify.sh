#!/usr/bin/env sh
set -eu

BUILD_DIR="${TMPDIR:-/tmp}/creator-course-buckets-classes"
mkdir -p "$BUILD_DIR"
find src/main/java src/test/java -name '*.java' -print > "$BUILD_DIR/sources.txt"
javac -d "$BUILD_DIR" @"$BUILD_DIR/sources.txt"
java -ea -cp "$BUILD_DIR" education.creator.CourseTenantServiceTest
