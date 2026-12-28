import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageWriterSpi;

/** Standalone preview failure unit against synthetic inputs and an isolated JVM ImageIO registry. */
public final class GenerateDepositTexturesUnit {
    public static void main(String[] args) throws Exception {
        var root = Files.createTempDirectory("deposit-preview-unit-");
        var hosts = Files.createDirectories(root.resolve("art/host-textures/minecraft-1.20.1"));
        var host = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (String name : new String[]{"stone", "deepslate", "deepslate_top"})
            require(ImageIO.write(host, "png", hosts.resolve(name + ".png").toFile()), "fixture host PNG");
        var master = root.resolve("master.png");
        var overlay = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 1024; y++) for (int x = 0; x < 320; x++) overlay.setRGB(x, y, 0xff112233);
        require(ImageIO.write(overlay, "png", master.toFile()), "fixture master PNG");
        var registry = IIORegistry.getDefaultInstance();
        var writers = new ArrayList<ImageWriterSpi>();
        registry.getServiceProviders(ImageWriterSpi.class, true).forEachRemaining(writer -> {
            if (Arrays.stream(writer.getFormatNames()).anyMatch("png"::equalsIgnoreCase)) writers.add(writer);
        });
        require(!writers.isEmpty(), "fixture starts with working PNG format");
        var messages = new ByteArrayOutputStream();
        var original = System.out;
        try (var capture = new PrintStream(messages)) {
            writers.forEach(registry::deregisterServiceProvider);
            System.setOut(capture);
            require(!ImageIO.getImageWritersByFormatName("png").hasNext(), "negative fixture removed only PNG writers");
            try {
                GenerateDepositTextures.preview(root, "coal_measures", 0, master, root.resolve("preview"));
                throw new AssertionError("unchecked missing PNG writer");
            } catch (IOException expected) {
                require(expected.getMessage().contains("cannot write") && expected.getMessage().contains("coal_measures_0_north.png"),
                        "error identifies failed PNG: " + expected);
            }
        } finally {
            System.setOut(original);
            writers.forEach(registry::registerServiceProvider);
        }
        require(!messages.toString().contains("previewed"), "false writer result cannot emit successful preview marker");
        System.out.println("Missing PNG writer rejects actual --preview write path without a success marker");
    }
    private static void require(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }
}
