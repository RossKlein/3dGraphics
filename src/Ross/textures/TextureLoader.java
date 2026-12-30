package Ross.textures;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.function.Function;

/**
 * Loads images from the classpath in two halves, so that the slow decode can run
 * on a worker thread and only the upload needs the GL thread.
 */
public final class TextureLoader {

    /** Decoded pixels, tightly packed, top row first. */
    public record Image(ByteBuffer pixels, int width, int height, int channels) {}

    private TextureLoader() {}

    /**
     * Reads and decodes a JPEG/PNG from the classpath.  Makes no GL calls.
     *
     * @param channels components per pixel of the result: 3 (RGB) or 4 (RGBA)
     */
    public static Image decode(String classpathPath, int channels) {
        return decoded(classpathPath, channels, image -> {
            // Copied to a garbage-collected buffer: a cancelled load drops the
            // result without ever freeing it.
            ByteBuffer pixels = BufferUtils.createByteBuffer(image.pixels.remaining());
            pixels.put(image.pixels.duplicate()).flip();
            return new Image(pixels, image.width, image.height, channels);
        });
    }

    /**
     * As {@link #decode}, but without a copy, for large images that something else is made of.
     *
     * @param use gets the image, whose pixels are gone once it returns
     */
    public static <T> T decoded(String classpathPath, int channels, Function<Image, T> use) {
        ByteBuffer file = readResource(classpathPath);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer c = stack.mallocInt(1);

            ByteBuffer decoded = STBImage.stbi_load_from_memory(file, w, h, c, channels);
            if (decoded == null) {
                throw new IllegalStateException("STB failed to load [" + classpathPath + "]: "
                        + STBImage.stbi_failure_reason());
            }
            try {
                // A duplicate, because STB is given the address at the buffer's position to free.
                return use.apply(new Image(decoded.duplicate(), w.get(0), h.get(0), channels));
            } finally {
                STBImage.stbi_image_free(decoded);
            }
        } finally {
            MemoryUtil.memFree(file);
        }
    }

    /** Creates a mipmapped, repeating texture.  Must be called on the GL thread. */
    public static Texture upload(Image image) {
        int format = image.channels() == 3 ? GL11.GL_RGB : GL11.GL_RGBA;

        int id = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        // RGB rows are not necessarily a multiple of the default four bytes.
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format,
                image.width(), image.height(), 0, format, GL11.GL_UNSIGNED_BYTE, image.pixels());
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        return new Texture(id, image.width(), image.height());
    }

    /** The whole resource in native memory, which the caller must free. */
    private static ByteBuffer readResource(String classpathPath) {
        try (InputStream in = TextureLoader.class.getResourceAsStream(classpathPath)) {
            if (in == null) {
                throw new IllegalStateException("Texture not found on classpath: " + classpathPath);
            }
            byte[] bytes = in.readAllBytes();
            ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
            buffer.put(bytes).flip();
            return buffer;
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't read texture " + classpathPath, e);
        }
    }
}
