import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** Compile the original transparent icon sheets at TV resolution.
 * Ship the remote as one self-contained response, with no new server routes. */
class PackUi {
    // Keep source files independent for development. Avoid a WebView request
    // and Android asset lookup per file on the startup path.
    static String bundle(Path src,Path dest,String html,String pattern,String name,java.util.Set<Path> bundled) throws IOException {
        var matches=Pattern.compile(pattern).matcher(html);
        var body=new StringBuilder();
        boolean script=name.endsWith(".js");
        if(!matches.find())throw new IOException("Missing startup assets for "+name);
        int first=matches.start();
        do {
            var file=src.resolve(matches.group(1));
            bundled.add(file);
            body.append(Files.readString(file)).append(script?"\n;\n":"\n");
        } while(matches.find());
        Files.writeString(dest.resolve(name),body);
        String tag=script?"<script src=\""+name+"\"></script>":"<link rel=\"stylesheet\" href=\""+name+"\">";
        return html.substring(0,first)+tag+matches.replaceAll("").substring(first);
    }
    static void sprite(Path source, Path dest, String name, int w, int h) throws IOException {
        var original = ImageIO.read(source.resolve(name).toFile());
        var output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var graphics = output.createGraphics();
        try {
            graphics.drawImage(original.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        } finally {
            graphics.dispose();
        }
        if (!ImageIO.write(output, "png", dest.resolve(name).toFile()))
            throw new IOException("Missing PNG encoder");
    }

    public static void main(String[] args) throws IOException {
        var src = Path.of("assets");
        var dest = Files.createDirectories(Path.of(args[0]));
        var html=Files.readString(src.resolve("index.html"));
        var bundled=new java.util.HashSet<Path>();
        html=bundle(src,dest,html,"<link rel=\"stylesheet\" href=\"([^\"]+[.]css)\">","startup.css",bundled);
        html=html.replace("<link rel=\"stylesheet\" href=\"startup.css\">",
            "<style>"+Files.readString(dest.resolve("startup.css"))+"</style>");
        Files.delete(dest.resolve("startup.css"));
        html=bundle(src,dest,html,"<script src=\"([^\"]+[.]js)\"></script>","startup.js",bundled);
        Files.writeString(dest.resolve("index.html"),html);
        sprite(src, dest, "navigation-ice.png", 256, 128);
        sprite(src, dest, "settings-ice.png", 810, 486);
        sprite(src, dest, "control-ice.png", 320, 256);
        var sheet = Base64.getEncoder().encodeToString(Files.readAllBytes(dest.resolve("control-ice.png")));
        var icons = Files.readString(src.resolve("ice.css"))
            .replace("url('control-ice.png')", "url('data:image/png;base64," + sheet + "')");
        var remote = Files.readString(src.resolve("remote.html"))
            .replace("<link rel=\"stylesheet\" href=\"ice.css\">", "<style>" + icons + "</style>")
            .replace("style-src 'unsafe-inline' 'self'; img-src data: 'self';", "style-src 'unsafe-inline'; img-src data:;");
        if (!remote.contains(sheet)) throw new IOException("Missing remote control icons");
        Files.writeString(dest.resolve("remote.html"),remote);
        try (var files = Files.newDirectoryStream(src)) {
            for (var file : files) {
                var out = dest.resolve(file.getFileName());
                if (Files.isRegularFile(file) && !bundled.contains(file) && !Files.exists(out)) Files.copy(file,out);
            }
        }
    }
}
