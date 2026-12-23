#!/usr/bin/env python3
import argparse
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ORIGINAL = "https://github.com/SimonSchubert/omalauncher.git"
GRADLE = "app/build.gradle.kts"
BASELINE = "app/src/test/resources/comment-baseline.txt"
VERSION = re.compile(r'^(\s*)version(Code|Name) = .*$', re.M)
OURS = ("README.md", ".github/", "fastlane/", "store/", "docs/screenshots/")


def git(*args, check=True):
    run = subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)
    if check and run.returncode:
        sys.exit(f"git {' '.join(args)}: {run.stderr.strip() or run.stdout.strip()}")
    return run


def version_of(text):
    code = re.search(r"versionCode = (\d+)", text)
    name = re.search(r'versionName = "([^"]+)"', text)
    return int(code[1]), name[1]


def next_version(theirs, ours):
    code, name = version_of(theirs)
    ours_code, ours_name = version_of(ours)
    if ours_code // 100 == code:
        return ours_code + 1, f"{name}.{ours_code % 100 + 1}"
    return code * 100 + 1, f"{name}.1"


def stage(number, path):
    return git("show", f":{number}:{path}").stdout


def merge_texts(ours, base, theirs):
    with tempfile.TemporaryDirectory() as folder:
        files = []
        for name, text in (("ours", ours), ("base", base), ("theirs", theirs)):
            file = Path(folder, name)
            file.write_text(text)
            files.append(str(file))
        run = subprocess.run(["git", "merge-file", "-p", *files], capture_output=True, text=True)
    return run.stdout if run.returncode == 0 else None


def write_version(text, code, name):
    text = re.sub(r"versionCode = \d+", f"versionCode = {code}", text, count=1)
    return re.sub(r'versionName = "[^"]+"', f'versionName = "{name}"', text, count=1)


def merge_gradle():
    blank = lambda text: VERSION.sub(r"\1version\2 = 0", text)
    merged = merge_texts(*(blank(stage(n, GRADLE)) for n in (2, 1, 3)))
    if merged is None:
        return False
    ours = [m.group(0) for m in VERSION.finditer(stage(2, GRADLE))]
    (ROOT / GRADLE).write_text(VERSION.sub(lambda _: ours.pop(0), merged))
    git("add", "--", GRADLE)
    return True


def settle(path):
    if path == GRADLE:
        return merge_gradle()
    if path == BASELINE or path.startswith(OURS):
        if git("checkout", "--ours", "--", path, check=False).returncode:
            return False
        git("add", "--", path)
        return True
    return False


def output(file, **values):
    for key, value in values.items():
        print(f"{key}={value}")
    if file:
        with open(file, "a") as out:
            out.writelines(f"{key}={value}\n" for key, value in values.items())


def main():
    parser = argparse.ArgumentParser(description="Merge the original Omalauncher into the branch checked out here. Nothing is pushed; a conflict only a person can settle leaves the branch as it was and ends with exit code 2.")
    parser.add_argument("--from", dest="source", default=ORIGINAL, help="the original's repository")
    parser.add_argument("--branch", default="main")
    parser.add_argument("--output", help="a file to add merged=, version= and conflicts= to, like $GITHUB_OUTPUT")
    args = parser.parse_args()

    if git("status", "--porcelain", "--untracked-files=no").stdout.strip():
        sys.exit("commit or stash your changes first")
    git("fetch", "--quiet", args.source, args.branch)
    theirs = git("rev-parse", "FETCH_HEAD").stdout.strip()
    if git("merge-base", "--is-ancestor", theirs, "HEAD", check=False).returncode == 0:
        output(args.output, merged="false")
        return
    ours_gradle = git("show", f"HEAD:{GRADLE}").stdout
    code, name = next_version(git("show", f"{theirs}:{GRADLE}").stdout, ours_gradle)

    git("merge", "--no-commit", "--no-ff", theirs, check=False)
    if not Path(ROOT, git("rev-parse", "--git-path", "MERGE_HEAD").stdout.strip()).exists():
        sys.exit("git could not start the merge")
    conflicts = git("diff", "--name-only", "--diff-filter=U").stdout.splitlines()
    left = [path for path in conflicts if not settle(path)]
    if left:
        git("merge", "--abort")
        output(args.output, merged="false", conflicts=" ".join(left))
        sys.exit(2)

    gradle = ROOT / GRADLE
    gradle.write_text(write_version(gradle.read_text(), code, name))
    git("add", "--", GRADLE)
    git("commit", "--quiet", "-m", f"Merge Omalauncher {version_of(git('show', f'{theirs}:{GRADLE}').stdout)[1]} from the original")
    output(args.output, merged="true", version=name)


if __name__ == "__main__":
    main()
