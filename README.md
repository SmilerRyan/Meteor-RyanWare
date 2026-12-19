<p align="center">
  <img src="knowledge_book.png" width="100" alt="Knowledge Book"/>
</p>

<h1 align="center">RyanWare Meteor Addon</h1>
<p align="center">A powerful addon for Meteor Client designed to make things easier</p>

<p align="center">
  <b>Automation • Combat • Chat • Entertainment • AI • Utility • Experimental</b>
</p>

<p align="center">
    [<a href="https://github.com/SmilerRyan/Meteor-RyanWare">View on GitHub</a>]
    [<a href="https://github.com/SmilerRyan/Meteor-RyanWare/archive/refs/heads/main.zip">Download source as zip</a>]
    [<a href="#installation">Installation Guide</a>]
    [<a href="https://github.com/SmilerRyan/Meteor-RyanWare/commits/main/">Commit History</a>]
</p>

---

## Overview

**RyanWare** is a large **addon** that adds dozens of modules, commands, and utilities for you to use on **Meteor Client**.

The standalone build already includes Meteor Client. The addon build needs you to install Meteor Client yourself.

This addon is made for **Minecraft 26.3** with **Meteor Client 26.3**.<br>
Other versions are not supported.

Many modules are experimental, educational or server dependent.<br>
You are responsible for any usage, including server bans, use it responsibly.<br>
Using its features on servers that give you any advantage could be considered cheating.

## If you're looking for RyanWare for 1.21.11
Please use [this fork](https://github.com/piolunson/good-version-ryanware) by piolunson. This is a seperate continuation project, if it's falling behind or there are problems with it that don't appear in original ryanware make an issue THERE, it is not planned to have any differences from the current source other than recreating for for that version of the game.

---

<b id="installation"></b>
## Easy Installation

1. Download the standalone version from GitHub: <a href="RyanWare-standalone.jar">RyanWare-standalone.jar</a>
2. Delete the `Meteor Client` jar if you have it (the standalone jar includes the correct version).
3. Put `RyanWare-standalone.jar` in your `.minecraft/mods` folder.
4. Launch the game using Fabric for Minecraft 26.3 (required).

---

## Building

You need **Java 25** to build. The Gradle wrapper in this folder uses Gradle 9.8.1.

```
./gradlew clean build --no-daemon
```

On Windows, you can run `#build.bat` instead. To download the build tools first, run `#install_build_tools.bat`.

Output:

```
./build/libs/meteor-RyanWare-0.1-addon.jar
./build/libs/meteor-RyanWare-0.1-standalone.jar
```

The standalone jar bundles `meteor-client-26.3-60.jar` from this folder.

---

## License and credits

Licensed under **GPL v3** (The same as Meteor Client).

You must:

* Open-source your project if using this code
* Credit this project
* Use the same license

Credits:

* Meteor Development Team (For making Meteor Client and APIs) [<a href="https://github.com/MeteorDevelopment">Source</a>]
* AntiCope for their Meteor Crash Addon (used as addon starting base) [<a href="https://github.com/AntiCope/meteor-crash-addon/tree/0d64cc11330447d2821747f0b7f7566d6192b258">Source</a>]
* ChatGPT and other various AIs (For development on the RyanWare source code)
* All RyanWare contributors (For testing, suggesting, or providing code for this project)
