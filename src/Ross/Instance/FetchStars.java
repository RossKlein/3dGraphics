package Ross.Instance;

import Ross.Modules.space.StarMap;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Gets NASA's picture of the sky and makes the file of it that the game uses, see {@link StarMap}. Run it once on each computer, from the project's
 * folder: by its green arrow, or {@code scripts/fetch-stars.bat}. The game has a black sky without stars until then.
 *
 * <p>Argument, if any: the picture, if it is on this computer already. It is left where it is then.
 */
public final class FetchStars {

    private static final String FROM = "https://assets.science.nasa.gov/content/dam/science/cds/svs/a000000/a004800/a004851/starmap_2020_16k.exr";
    private static final long   BYTES = 443_485_587L;
    /** So that nothing else is ever taken for it. */
    private static final String SHA_256 = "19a1351f00c386a6e5eec4d67af96d5fc71edf6a1189941579b9498b52e7589a";

    public static void main(String[] args) throws Exception {
        boolean own     = args.length > 0;
        Path    picture = own ? Path.of(args[0]) : StarMap.FILE.resolveSibling("starmap_2020_16k.exr");
        if (!own && !(Files.exists(picture) && Files.size(picture) == BYTES)) download(picture);

        System.out.println("[Stars] Checking it");
        if (!hash(picture).equals(SHA_256)) {
            throw new IOException(picture + " is not the picture that was expected." + (own ? "" : " Delete it and try again."));
        }
        System.out.println("[Stars] Making " + StarMap.FILE);
        StarMap.make(picture);
        if (!own) Files.delete(picture);
        System.out.println("[Stars] Done: " + (Files.size(StarMap.FILE) >> 20) + " MB");
    }

    private static void download(Path to) throws IOException, InterruptedException {
        System.out.println("[Stars] Downloading " + (BYTES >> 20) + " MB from " + FROM);
        Files.createDirectories(to.toAbsolutePath().getParent());
        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpResponse<InputStream> answer = client.send(HttpRequest.newBuilder(URI.create(FROM)).build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = answer.body(); OutputStream out = Files.newOutputStream(to)) {
            if (answer.statusCode() != 200) throw new IOException("NASA's server answered " + answer.statusCode());
            byte[] some = new byte[1 << 20];
            long   done = 0, said = 0;
            for (int more = in.read(some); more >= 0; more = in.read(some)) {
                out.write(some, 0, more);
                done += more;
                if (done > BYTES) throw new IOException("The picture is longer than expected");
                if (done - said >= BYTES / 10) {
                    said = done;
                    System.out.println("[Stars] " + 100 * done / BYTES + "%");
                }
            }
        }
    }

    private static String hash(Path file) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] some = new byte[1 << 20];
            for (int more = in.read(some); more >= 0; more = in.read(some)) digest.update(some, 0, more);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private FetchStars() { }
}