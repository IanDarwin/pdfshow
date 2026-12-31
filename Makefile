run:
	mvn -Prun clean package exec:java
install:
	git pull
	mvn clean package assembly:single
	rm -f ~/lib/pdfshow*
	cp target/pdfshow-1.?.?*-jar-with-dependencies.jar ~/lib
webpages:
	cd website; make
win-reinstall:	install
	sh mkinstaller -b && winget uninstall pdfshow && start *.msi
clean:
	rm -fr pdfshow-runtime target
clobber:
	rm pdfshow-1.?.?* # gets rpm, dep, exe, etc.
