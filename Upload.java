import java.nio.file.*;
import java.util.*;

class Upload {
    static final Path key = Path.of(System.getProperty("user.home"), ".purehub", "upload.p12");
    static String secret;
    static void tool(String name, String... args) throws Exception {
        String ext = System.getProperty("os.name").startsWith("Windows") ? ".exe" : "";
        var cmd = new ArrayList<String>();
        cmd.add(Path.of(System.getProperty("java.home"), "bin", name + ext).toString());
        cmd.addAll(Arrays.asList(args));
        cmd.add(1,"PUREHUB_LOCAL_PASSWORD");
        cmd.add(1,"-storepass:env");
        var process = new ProcessBuilder(cmd).inheritIO();
        process.environment().put("PUREHUB_LOCAL_PASSWORD",secret);
        if (process.start().waitFor() != 0)
            throw new IllegalStateException(name + " failed");
    }

    public static void main(String[] args) throws Exception {
        var console = System.console();
        if (console == null) throw new IllegalStateException("Run in an interactive terminal.");
        char[] password = console.readPassword("Upload keystore password (at least 12 ASCII characters): ");
        if (password == null) return;
        secret = new String(password);
        Arrays.fill(password,'\0');
        if (!secret.matches("[ -~]{12,}")) throw new IllegalArgumentException("Use 12+ ASCII characters.");
        if (args.length == 2 && args[0].equals("init")) {
            Path backup = Path.of(args[1]).toRealPath().resolve("PureHUB-upload.p12");
            if (backup.startsWith(Path.of("").toRealPath()) || Files.exists(backup))
                throw new IllegalArgumentException("Select an external backup folder without an existing key.");
            if (Files.notExists(key)) {
                char[] repeat = console.readPassword("Repeat the new password: ");
                if (repeat == null || !secret.equals(new String(repeat))) throw new IllegalArgumentException("Passwords differ.");
                Arrays.fill(repeat,'\0');
                Files.createDirectories(key.getParent());
                tool("keytool","-genkeypair","-keystore",key.toString(),"-storetype","PKCS12",
                    "-alias","upload","-keyalg","RSA","-keysize","3072","-validity","10000",
                    "-dname","CN=PureHUB Upload");
            } else System.out.println("Using existing key. No new key generated.");
            tool("keytool","-list","-keystore",key.toString(),"-alias","upload");
            Files.copy(key,backup);
            if (Files.mismatch(key,backup) != -1) throw new IllegalStateException("Backup failed");
            System.out.println("Verified copy: " + backup);
        } else if (args.length == 2 && args[0].equals("sign")) {
            if (!Files.isRegularFile(key)) throw new IllegalStateException("Restore your upload key first.");
            Path input = Path.of(args[1]).toRealPath();
            String file = input.getFileName().toString();
            if (!file.endsWith(".aab")) throw new IllegalArgumentException("Expected .aab");
            Path out = input.resolveSibling(file.substring(0,file.length()-4)+"-signed.aab");
            if (Files.exists(out)) throw new FileAlreadyExistsException(out.toString());
            Path tmp = Files.createTempFile(input.getParent(),"upload-", ".aab");
            try {
                tool("jarsigner","-keystore",key.toString(),"-signedjar",tmp.toString(),input.toString(),"upload");
                tool("jarsigner","-verify","-strict","-keystore",key.toString(),tmp.toString(),"upload");
                Files.move(tmp,out);
                System.out.println("Verified: " + out);
            } finally { Files.deleteIfExists(tmp); }
        } else throw new IllegalArgumentException("java Upload.java init BACKUP_FOLDER | sign FILE.aab");
    }
}
