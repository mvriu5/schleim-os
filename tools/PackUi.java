import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import javax.imageio.ImageIO;

/** Compile the original transparent icon sheets at TV resolution.
 * Ship the remote as one self-contained response, with no new server routes. */
class PackUi {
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
                if (Files.isRegularFile(file) && !Files.exists(out)) Files.copy(file,out);
            }
        }
    }
}
