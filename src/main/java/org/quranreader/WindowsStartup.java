package org.quranreader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * The per-user "start with Windows" entry. Registry files are used instead of command-line
 * values because they carry quotes and non-Latin user names without conversion.
 */
public final class WindowsStartup {
    public static final String BACKGROUND="--background";
    private static final String RUN="HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static final String APPROVED="HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run";
    private static final String NAME="QuranReader";
    private final String executable;

    public WindowsStartup(){this(System.getProperty("jpackage.app-path"));}
    WindowsStartup(String executable){this.executable=executable;}

    /** Only a packaged application has an executable that Windows can start. */
    public boolean supported(){return executable!=null&&!executable.isBlank();}

    /** Reads the current choice, and repairs an entry left behind by a moved or replaced copy. */
    public boolean enabled() throws IOException {
        if(!supported())return false;
        var command=command(export(RUN));
        if(command.isEmpty())return false;
        if(!approved(export(APPROVED)))return false;
        var target=executable(command.get());
        if(target.isEmpty()||!Files.isRegularFile(Path.of(target.get())))set(true);
        return true;
    }
    public void set(boolean enabled) throws IOException {
        if(!supported())throw new IOException("Not running as a packaged application.");
        Path file=Files.createTempFile("quranreader-startup",".reg");
        try {
            Files.writeString(file,"\uFEFF"+registryFile(executable,enabled),StandardCharsets.UTF_16LE);
            if(run("import",file.toString())!=0)throw new IOException("Windows did not accept the startup setting.");
        } finally {Files.deleteIfExists(file);}
    }
    static String registryFile(String executable,boolean enabled) {
        String value=enabled?"\""+escape("\""+executable+"\" "+BACKGROUND)+"\"":"-";
        String text="Windows Registry Editor Version 5.00\r\n\r\n["+RUN+"]\r\n\""+NAME+"\"="+value+"\r\n";
        // Choosing the option again also undoes an earlier "Disabled" in Task Manager.
        return enabled?text+"\r\n["+APPROVED+"]\r\n\""+NAME+"\"=-\r\n":text;
    }
    static Optional<String> command(String exported) {
        var match=Pattern.compile("(?m)^\""+NAME+"\"=\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(exported);
        return match.find()?Optional.of(match.group(1).replaceAll("\\\\(.)","$1")):Optional.empty();
    }
    static Optional<String> executable(String command) {
        int end=command.startsWith("\"")?command.indexOf('"',1):-1;
        return end<0?Optional.empty():Optional.of(command.substring(1,end));
    }
    private static String escape(String value){return value.replace("\\","\\\\").replace("\"","\\\"");}
    static boolean approved(String exported) {
        var match=Pattern.compile("(?im)^\""+NAME+"\"=hex:([0-9a-f]{2}),").matcher(exported);
        return !match.find()||(Integer.parseInt(match.group(1),16)&1)==0;
    }
    private static String export(String key) throws IOException {
        Path file=Files.createTempFile("quranreader-startup",".reg");
        try {
            // A missing key simply means that nothing starts with Windows for this user.
            return run("export",key,file.toString(),"/y")==0?Files.readString(file,StandardCharsets.UTF_16LE):"";
        } finally {Files.deleteIfExists(file);}
    }
    private static int run(String... arguments) throws IOException {
        var command=new ArrayList<>(List.of(Path.of(System.getenv().getOrDefault("SystemRoot","C:\\Windows"),"System32","reg.exe").toString()));
        command.addAll(List.of(arguments));
        var process=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if(process.waitFor(10,TimeUnit.SECONDS))return process.exitValue();
            process.destroyForcibly();throw new IOException("The Windows registry did not respond.");
        } catch(InterruptedException e){process.destroyForcibly();Thread.currentThread().interrupt();throw new IOException(e);}
    }
}
