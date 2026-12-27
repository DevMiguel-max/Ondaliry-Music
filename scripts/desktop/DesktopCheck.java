import java.io.File;
import java.util.List;
import java.util.Locale;

// Run in a separate JVM without opening the library, contacting services or writing preferences.
public final class DesktopCheck {
    public static void main(String[] args) throws Exception {
        for (String name : List.of("com.maxrave.simpmusic.MainKt", "org.jetbrains.skiko.SkiaLayer",
                "androidx.sqlite.driver.bundled.BundledSQLiteDriver", "com.sun.jna.Native")) {
            Class.forName(name, false, DesktopCheck.class.getClassLoader());
        }
        var library = Class.forName("com.sun.jna.NativeLibrary");
        var load = library.getMethod("getInstance", String.class);
        var paths = args[0].equals("system") ? List.of("mpv","libmpv.so.2","libmpv.so.1")
                : List.of(new File(args[0]).getAbsolutePath());
        for (var path : paths) {
            try {
                Object mpv = load.invoke(null, path);
                Object version = library.getMethod("getFunction", String.class).invoke(mpv, "mpv_client_api_version");
                int api = (int) version.getClass().getMethod("invokeInt", Object[].class).invoke(version, (Object) new Object[0]);
                System.out.printf(Locale.ROOT, "OK - libmpv API %d.%d%n", api >>> 16, api & 65535);
                return;
            } catch (java.lang.reflect.InvocationTargetException e) {
                System.err.println(e.getCause());
            }
        }
        throw new IllegalStateException("MPV indisponível. Confira as dependências de áudio.");
    }
}
