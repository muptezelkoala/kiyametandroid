package com.winlator.kiyamet;

import android.content.Context;
import android.os.Environment;

import com.winlator.box64.Box64Preset;
import com.winlator.container.AudioDrivers;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.container.DXWrappers;
import com.winlator.container.GraphicsDrivers;
import com.winlator.core.Callback;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Kıyametin Öncüleri için tek, sabit Wine container'ını yönetir.
 * Genel amaçlı Winlator'daki çoklu container yapısının yerine geçer.
 */
public final class GameSetup {
    public static final String CONTAINER_NAME = "Kiyametin Onculeri";

    /**
     * Mali (Adreno olmayan) GPU'lar için başlangıç ön ayarı:
     * WineD3D (D3D9 -> OpenGL) + Gladio OpenGL sürücüsü; Vulkan tarafında Vortek.
     * Hangi ön ayarın varsayılan olacağı (d) aşamasındaki cihaz testleriyle kesinleşecek.
     */
    public static final String DEFAULT_GRAPHICS_DRIVER = GraphicsDrivers.VORTEK + "," + GraphicsDrivers.GLADIO;
    public static final String DEFAULT_DXWRAPPER = DXWrappers.WINED3D;
    public static final String DEFAULT_SCREEN_SIZE = "1280x720";
    /** assets içindeki rootfs/container arşivleri değiştiğinde artırın: eski kurulum silinip yeniden kurulur. */
    public static final int ASSETS_REVISION = 2;

    private GameSetup() {}

    /** Mevcut oyun container'ını döndürür, yoksa null. */
    public static Container findContainer(ContainerManager manager) {
        for (Container container : manager.getContainers()) {
            if (CONTAINER_NAME.equals(container.getName())) return container;
        }
        return manager.getContainers().isEmpty() ? null : manager.getContainers().get(0);
    }

    /** Container yoksa oluşturur. Callback UI thread'inde çağrılır; hata durumunda null gelir. */
    public static void ensureContainer(Context context, Callback<Container> callback) {
        ContainerManager manager = new ContainerManager(context);
        Container existing = findContainer(manager);
        if (existing != null) {
            callback.call(existing);
            return;
        }

        try {
            JSONObject data = new JSONObject();
            data.put("name", CONTAINER_NAME);
            data.put("screenSize", DEFAULT_SCREEN_SIZE);
            data.put("envVars", Container.DEFAULT_ENV_VARS);
            data.put("graphicsDriver", DEFAULT_GRAPHICS_DRIVER);
            data.put("dxwrapper", DEFAULT_DXWRAPPER);
            data.put("audioDriver", AudioDrivers.ALSA);
            data.put("wincomponents", Container.DEFAULT_WINCOMPONENTS);
            data.put("drives", Container.DEFAULT_DRIVES);
            data.put("box64Preset", Box64Preset.DEFAULT);
            manager.createContainerAsync(data, callback);
        }
        catch (JSONException e) {
            callback.call(null);
        }
    }

    // ---------------------------------------------------------------------
    // (b) Resmi launcher kurulumu
    // ---------------------------------------------------------------------

    public static final String OFFICIAL_SITE = "https://kiyametoyun.net/";
    private static final String EXTRA_SHORTCUT = "kiyametShortcut";
    private static final String INSTALLER_DIR = ".wine/drive_c/KiyametKurulum";
    /** Dosya/kısayol adında aranacak ifadeler (küçük harf, Türkçe karakterler sadeleştirilmiş). */
    private static final String[] NAME_HINTS = {"kiyamet", "onculer", "istanbul"};

    /** "Kıyametin Öncüleri" -> "kiyametin onculeri" (eşleştirme için). */
    static String normalize(String name) {
        String s = name.toLowerCase(new Locale("tr", "TR"));
        return s.replace('ı', 'i').replace('ö', 'o').replace('ü', 'u')
                .replace('ş', 's').replace('ç', 'c').replace('ğ', 'g');
    }

    static boolean matchesGameName(String name) {
        String n = normalize(name);
        for (String hint : NAME_HINTS) if (n.contains(hint)) return true;
        return false;
    }

    private static boolean isInstallerFile(File file) {
        String n = file.getName().toLowerCase(Locale.ROOT);
        return file.isFile() && (n.endsWith(".exe") || n.endsWith(".msi"));
    }

    /**
     * İndirilenler klasöründeki olası kurulum dosyaları. Adında oyunun adı geçenler
     * önce gelir; hiçbiri yoksa tüm .exe/.msi dosyaları (en yeni önce) döner.
     */
    public static ArrayList<File> findSetupCandidates() {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        ArrayList<File> named = new ArrayList<>();
        ArrayList<File> others = new ArrayList<>();
        File[] files = downloads.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!isInstallerFile(file)) continue;
                if (matchesGameName(file.getName())) named.add(file); else others.add(file);
            }
        }
        java.util.Comparator<File> newestFirst = (a, b) -> Long.compare(b.lastModified(), a.lastModified());
        named.sort(newestFirst);
        others.sort(newestFirst);
        return named.isEmpty() ? others : named;
    }

    /** Kurulum dosyasını container'ın C: sürücüsüne kopyalar (dosyanın kendisi değiştirilmez). */
    public static File copyInstallerIntoContainer(Container container, File source) {
        File dir = new File(container.getRootDir(), INSTALLER_DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        File target = new File(dir, source.getName());
        if (target.isFile() && target.length() == source.length()) return target;
        try (InputStream in = new java.io.FileInputStream(source); OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return target;
        }
        catch (Exception e) {
            target.delete();
            return null;
        }
    }

    /** Daha önce kaydedilmiş ve hâlâ var olan launcher kısayolu; yoksa null. */
    public static File getSavedLauncherShortcut(Container container) {
        String path = container.getExtra(EXTRA_SHORTCUT);
        if (path.isEmpty()) return null;
        File file = new File(path);
        return file.isFile() ? file : null;
    }

    public static void saveLauncherShortcut(Container container, File shortcut) {
        container.putExtra(EXTRA_SHORTCUT, shortcut != null ? shortcut.getPath() : null);
        container.saveData();
    }

    /**
     * Kurulumun Wine'da oluşturduğu .desktop kısayollarını (Masaüstü ve Başlat menüsü) tarar.
     * Adında oyunun adı geçenler önce gelir. Kaldırma (uninstall) kısayolları elenir.
     */
    public static ArrayList<File> findLauncherShortcuts(Container container) {
        ArrayList<File> all = new ArrayList<>();
        collectDesktopFiles(new File(container.getUserDir(), "Desktop"), all, 0);
        collectDesktopFiles(new File(container.getRootDir(), ".local/share/applications"), all, 0);

        ArrayList<File> named = new ArrayList<>();
        ArrayList<File> others = new ArrayList<>();
        for (File file : all) {
            String n = normalize(file.getName());
            if (n.contains("uninstall") || n.contains("kaldir") || n.contains("unins")) continue;
            if (matchesGameName(file.getName())) named.add(file); else others.add(file);
        }
        named.addAll(others);
        return named;
    }

    private static void collectDesktopFiles(File dir, ArrayList<File> out, int depth) {
        if (depth > 6) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) collectDesktopFiles(file, out, depth + 1);
            else if (file.getName().endsWith(".desktop")) out.add(file);
        }
    }

    public static boolean isGameNamed(File file) {
        return matchesGameName(file.getName());
    }

    /** "Kiyamet Launcher.desktop" -> "Kiyamet Launcher" */
    public static String displayName(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
