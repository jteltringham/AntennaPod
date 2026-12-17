#!/usr/bin/env python3
import re
import subprocess
import sys

ATTR = re.compile(r'^A: (?:http://schemas\.android\.com/apk/res/android:)?([\w-]+)(?:\(0x[0-9a-f]+\))?=(?:"([^"]*)"|(\S+))')


def parse(apk, aapt2):
    output = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk],
                            check=True, capture_output=True, text=True).stdout
    root = None
    stack = []
    for raw in output.splitlines():
        stripped = raw.lstrip()
        indent = len(raw) - len(stripped)
        if stripped.startswith("E: "):
            node = {"tag": stripped[3:].split(" ")[0], "attrs": {}, "children": []}
            while stack and stack[-1][0] >= indent:
                stack.pop()
            if stack:
                stack[-1][1]["children"].append(node)
            elif root is None:
                root = node
            stack.append((indent, node))
        elif stripped.startswith("A: ") and stack:
            match = ATTR.match(stripped)
            if match:
                stack[-1][1]["attrs"][match.group(1)] = match.group(2) if match.group(2) is not None \
                    else match.group(3)
    return root


def resource_strings(apk, aapt2):
    output = subprocess.run([aapt2, "dump", "resources", apk], check=True, capture_output=True, text=True).stdout
    values = {}
    current = None
    for line in output.splitlines():
        stripped = line.strip()
        match = re.match(r'^resource (0x[0-9a-f]+) ', stripped)
        if match:
            current = match.group(1)
            continue
        match = re.match(r'^\(.*?\) "(.*)"$', stripped)
        if match and current and current not in values:
            values[current] = match.group(1)
    return values


def walk(node):
    yield node
    for child in node["children"]:
        yield from walk(child)


def main():
    apk, aapt2, expected_package, report_path = sys.argv[1:5]
    root = parse(apk, aapt2)
    strings = resource_strings(apk, aapt2)
    nodes = list(walk(root))
    application_nodes = [n for c in root["children"] if c["tag"] == "application" for n in walk(c)]
    package = root["attrs"].get("package")
    errors = []
    lines = ["Manifest audit", "APK: " + apk, "Package: " + str(package)]
    if package != expected_package:
        errors.append("Package is %s, expected %s" % (package, expected_package))

    lines.append("")
    lines.append("Content provider authorities:")
    for node in application_nodes:
        if node["tag"] == "provider":
            value = node["attrs"].get("authorities", "")
            if value.startswith("@0x"):
                value = strings.get(value[1:], value)
            for authority in value.split(";"):
                ok = authority.startswith(expected_package + ".") or authority == expected_package
                lines.append("  %s %s (%s)" % ("ok  " if ok else "FAIL", authority, node["attrs"].get("name")))
                if not ok:
                    errors.append("Provider authority %s is not under %s" % (authority, expected_package))

    lines.append("")
    lines.append("Permissions defined by the app:")
    for node in root["children"]:
        if node["tag"] == "permission":
            name = node["attrs"].get("name", "")
            ok = name.startswith(expected_package + ".")
            lines.append("  %s %s" % ("ok  " if ok else "FAIL", name))
            if not ok:
                errors.append("Permission %s is not under %s and could clash with the official app" % (name, expected_package))

    lines.append("")
    lines.append("Custom intent actions (shared names with the official app; internal senders set the package):")
    actions = sorted({n["attrs"].get("name", "") for n in nodes
                      if n["tag"] == "action" and n["attrs"].get("name", "").startswith("de.danoeh.antennapod")})
    lines.extend("  " + action for action in actions)

    lines.append("")
    lines.append("Link and scheme handlers (a chooser appears when both apps are installed):")
    schemes = set()
    hosts = set()
    for node in nodes:
        if node["tag"] == "data":
            if "scheme" in node["attrs"]:
                schemes.add(node["attrs"]["scheme"])
            if "host" in node["attrs"]:
                hosts.add(node["attrs"]["host"])
    lines.append("  schemes: " + ", ".join(sorted(schemes)))
    lines.append("  hosts: " + ", ".join(sorted(hosts)))

    services = [n for n in nodes if n["tag"] == "service"]
    lines.append("")
    lines.append("Services with a foreground service type:")
    for node in services:
        if "foregroundServiceType" in node["attrs"]:
            lines.append("  %s: %s" % (node["attrs"].get("name"), node["attrs"]["foregroundServiceType"]))

    lines.append("")
    lines.append("Result: " + ("FAILED" if errors else "passed"))
    lines.extend("  " + error for error in errors)
    report = "\n".join(lines) + "\n"
    with open(report_path, "w", encoding="utf-8") as f:
        f.write(report)
    print(report)
    for error in errors:
        print("::error title=Manifest audit::" + error)
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
