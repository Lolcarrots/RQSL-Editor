The Renderable Quantitative Systems Language (RQSL) Editor is a code editor for the [RQSL programming language] (https://github.com/Lolcarrots/rqsl).

## Requirements
Java 17 or later (JDK), the jlatexmath jar (org.scilab.forge:jlatexmath on Maven Central), and the RQSL language.

The editor runs on both Linux and Windows, but the RQSL language is Linux-only.

## Installation
	bash build.sh
Run this inside of the folder that contains build.sh.

Select the location of the jlatexmath jar inside the editor.

## Use (either)
	./rqsl-editor [program.rqsl]
	java -jar rqsl-editor.jar

Select RQSL's `runtime` folder in Settings -> More settings (required only once) or use `RQSL_RUNTIME=/path/to/rqsl/runtime ./rqsl-editor`.
If nim, gcc, and/or swipl aren't found when the editor is started from the menu, add their folders under More settings -> Also look for programs in.

## Linux Icons (POSIX)
`sh add-to-menu.sh` adds the editor to the applications menu and gives `.rqsl` files its icon (`sh add-to-menu.sh remove` to take them out).
Run it again if the editor's folder is moved.
