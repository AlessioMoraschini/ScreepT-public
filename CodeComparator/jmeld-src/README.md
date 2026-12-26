# JMeld 3.4: source code and changes

The Code Comparator plugin contains [JMeld](https://github.com/albfan/jmeld), Copyright (C) 2007 Kees Kuip
and contributors, licensed under the GNU Lesser General Public License, version 2.1 or later
(text in `../license/License-LGPL.txt`).

- `jmeld-3.4.0-src.zip`: the complete source of the JMeld version used by the plugin, unmodified
  (tag `3.4.0` of https://github.com/albfan/jmeld, commit `484889a9365c099b03a127acc87a0ba9dc32a2a9`).
- `../jmeld-3.4.jar`: the original JMeld binary with its dependencies.

## Classes changed by ScreepT

These replace the original ones when the plugin is built; they are under the same license (LGPL):

- `../src/main/java/org/jmeld/ui/RevisionBar.java`
- `../src/main/java/org/jmeld/ui/SavePanelDialog.java`
- `../src/main/java/org/jmeld/ui/util/LookAndFeelManager.java`: never changes the look and feel of the host application

## Rebuild with a modified JMeld

1. Unzip the source, change it and build the jar with its dependencies (see its `README.md`).
2. Replace `jmeld-3.4.jar` in `../maven-repo/am/design/thirdparty/jmeld/3.4/`.
3. Build the `CodeComparator` module with Maven and Java 8.

## Libraries inside the JMeld jar

| Library | License | Source |
|---|---|---|
| SwingX 1.6.1, swing-layout 1.0.3 | LGPL 2.1 | https://repo1.maven.org/maven2/org/swinglabs/ |
| JIDE Common Layer 3.6.18 | GPL 2 with classpath exception | https://github.com/jidesoft/jide-oss |
| JavaHelp 2.0.05 | GPL 2 with classpath exception | https://repo1.maven.org/maven2/javax/help/javahelp/ |
| ICU4J 4.0.1 | ICU License | https://github.com/unicode-org/icu |
| MimeUtil 2.1.3 | Apache 2.0 | https://repo1.maven.org/maven2/eu/medsea/mimeutil/mime-util/ |
| L2FProd Common 6.9.1 | Apache 2.0 | https://repo1.maven.org/maven2/com/l2fprod/common/ |
| JGoodies Forms 1.0.5, Looks 2.2.1 | BSD | https://repo1.maven.org/maven2/com/jgoodies/ |
