#!/usr/bin/env python3
import glob
import os
import re
from xml.dom import minidom

WORKSPACE = os.environ.get("GITHUB_WORKSPACE", os.getcwd()).rstrip("/") + "/"
budget = {"left": 45}


def esc_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def esc_prop(text):
    return esc_data(text).replace(":", "%3A").replace(",", "%2C")


def annotate(title, message, path=None, line=None):
    if budget["left"] <= 0:
        return
    budget["left"] -= 1
    props = ["title=" + esc_prop(title[:200])]
    if path:
        if path.startswith(WORKSPACE):
            path = path[len(WORKSPACE):]
        props.append("file=" + esc_prop(path))
        if line:
            props.append("line=" + str(line))
    print("::error " + ",".join(props) + "::" + esc_data(message[:4000]), flush=True)


def gradle_log():
    if not os.path.isfile("gradle.log"):
        return
    with open("gradle.log", encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    compile_errors = 0
    for i, line in enumerate(lines):
        m = re.match(r"^(/\S+\.(?:java|kt|xml|gradle)):(\d+):(?:\d+:)? error: (.*)$", line)
        if m and compile_errors < 15:
            compile_errors += 1
            context = "\n".join([m.group(3)] + lines[i + 1:i + 3])
            annotate("Compile error", context, m.group(1), m.group(2))
    for i, line in enumerate(lines):
        if line.strip() == "* What went wrong:":
            block = []
            for follow in lines[i + 1:i + 40]:
                if follow.startswith("* Try:"):
                    break
                block.append(follow)
            annotate("Gradle: what went wrong", "\n".join(block).strip())


def test_failures():
    count = 0
    for path in sorted(glob.glob("**/build/test-results/**/TEST-*.xml", recursive=True)):
        dom = minidom.parse(path)
        for case in dom.getElementsByTagName("testcase"):
            for tag in ("failure", "error"):
                for node in case.getElementsByTagName(tag):
                    if count >= 10:
                        return
                    count += 1
                    text = node.getAttribute("message") + "\n" + "".join(
                        child.data for child in node.childNodes if child.nodeType == child.TEXT_NODE)
                    name = case.getAttribute("classname") + "." + case.getAttribute("name")
                    annotate("Test failure: " + name, "\n".join(text.strip().splitlines()[:20]))


def lint_results():
    for path in sorted(glob.glob("**/build/reports/lint-results-*.xml", recursive=True)):
        dom = minidom.parse(path)
        for issue in dom.getElementsByTagName("issue"):
            if issue.getAttribute("severity") not in ("Error", "Fatal"):
                continue
            locations = issue.getElementsByTagName("location")
            loc = locations[0] if locations else None
            annotate("Lint: " + issue.getAttribute("summary"),
                     issue.getAttribute("message") or issue.getAttribute("explanation"),
                     loc.getAttribute("file") if loc else None,
                     loc.getAttribute("line") if loc else None)


def checkstyle_results():
    path = "build/reports/checkstyle/checkstyle.xml"
    if not os.path.isfile(path):
        return
    dom = minidom.parse(path)
    for f in dom.getElementsByTagName("file"):
        for error in f.getElementsByTagName("error"):
            annotate("Checkstyle", error.getAttribute("message"), f.getAttribute("name"), error.getAttribute("line"))


gradle_log()
test_failures()
lint_results()
checkstyle_results()
if budget["left"] == 45:
    annotate("Build failed", "No error details were found in gradle.log or the reports.")
