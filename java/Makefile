.PHONY: compile run test

compile:
	javac --release 21 -d target/classes src/main/java/engineering/*.java

run: compile
	java -cp target/classes engineering.Main

test: compile
	javac --release 21 -cp target/classes -d target/test-classes src/test/java/engineering/*.java
	java -ea -cp target/classes:target/test-classes engineering.AppConfigTest
