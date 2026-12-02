package com.winlator.kiyamet;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;

import androidx.core.content.FileProvider;

import com.winlator.core.Callback;
import com.winlator.core.ProcessHelper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Oturum logları: Wine/Box64 çıktısı, başlatma komutu, Java çökmeleri.
 * Dosyalar uygulamanın özel klasöründe (files/logs) tutulur; son 5 oturum saklanır.
 * "Log Gönder" bunları + uygulamanın logcat kaydını tek bir zip'te toplar.
 */
public final class SessionLog {
    private static final int MAX_SESSIONS = 5;
    private static final SimpleDateFormat FILE_TS = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
    private static final SimpleDateFormat LINE_TS = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static PrintWriter writer;
    private static final Callback<String> processOutput = SessionLog::log;

    private SessionLog() {}

    public static File getLogDir(Context context) {
        File dir = new File(context.getFilesDir(), "logs");
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    /** Yeni oturum dosyası açar ve Wine/Box64 çıktısını yakalamaya başlar. */
    public static synchronized void startSession(Context context, String title) {
        endSession();
        File dir = getLogDir(context);
        pruneOldSessions(dir);
        try {
            File file = new File(dir, "oturum-" + FILE_TS.format(new Date()) + ".txt");
            writer = new PrintWriter(new FileWriter(file, true), true);
            log("=== " + title + " ===");
            log("Cihaz: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.HARDWARE + "), Android " + Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT);
            log("ABI: " + Arrays.toString(Build.SUPPORTED_ABIS));
            try {
                log("Uygulama: " + context.getPackageName() + " " + context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName);
            }
            catch (Exception e) {}
        }
        catch (Exception e) {
            writer = null;
        }
        ProcessHelper.addDebugCallback(processOutput);
    }

    public static synchronized void endSession() {
        ProcessHelper.removeDebugCallback(processOutput);
        if (writer != null) {
            writer.flush();
            writer.close();
            writer = null;
        }
    }

    public static synchronized void log(String line) {
        if (writer != null) writer.println(LINE_TS.format(new Date()) + " " + line);
    }

    public static void log(String message, Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        log(message + "\n" + sw);
    }

    /** Yakalanmamış Java hatalarını kaydeder (sonra sistemin varsayılan işleyicisine bırakır). */
    public static void installCrashHandler(Context context) {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous instanceof CrashHandler) return;
        final File crashFile = new File(getLogDir(context), "cokme-" + FILE_TS.format(new Date()) + ".txt");
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(previous, crashFile));
    }

    private static class CrashHandler implements Thread.UncaughtExceptionHandler {
        private final Thread.UncaughtExceptionHandler previous;
        private final File crashFile;

        CrashHandler(Thread.UncaughtExceptionHandler previous, File crashFile) {
            this.previous = previous;
            this.crashFile = crashFile;
        }

        @Override
        public void uncaughtException(Thread thread, Throwable e) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(crashFile, true))) {
                pw.println("Çökme (" + thread.getName() + "): " + new Date());
                e.printStackTrace(pw);
            }
            catch (Exception ignored) {}
            log("ÇÖKME", e);
            if (previous != null) previous.uncaughtException(thread, e);
        }
    }

    private static void pruneOldSessions(File dir) {
        File[] files = dir.listFiles((d, name) -> name.startsWith("oturum-") || name.startsWith("cokme-") || name.endsWith(".zip"));
        if (files == null || files.length < MAX_SESSIONS * 2) return;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = MAX_SESSIONS * 2; i < files.length; i++) files[i].delete();
    }

    /**
     * Tüm logları + logcat'i bir zip'e koyar, bir kopyasını İndirilenler/KiyametLoglari
     * klasörüne bırakır ve Android paylaş menüsünü açar. Arka plan thread'inde çağırın.
     * @return oluşturulan zip ya da null
     */
    public static File buildZip(Context context) {
        File dir = getLogDir(context);
        File zip = new File(dir, "kiyamet-log-" + FILE_TS.format(new Date()) + ".zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));
            if (files != null) {
                for (File file : files) {
                    out.putNextEntry(new ZipEntry(file.getName()));
                    try (FileInputStream in = new FileInputStream(file)) {
                        byte[] buf = new byte[16 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    out.closeEntry();
                }
            }
            out.putNextEntry(new ZipEntry("logcat.txt"));
            out.write(readLogcat().getBytes("UTF-8"));
            out.closeEntry();
        }
        catch (Exception e) {
            zip.delete();
            return null;
        }

        try {
            File publicDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "KiyametLoglari");
            if (publicDir.isDirectory() || publicDir.mkdirs()) {
                com.winlator.core.FileUtils.copy(zip, new File(publicDir, zip.getName()));
            }
        }
        catch (Exception ignored) {}
        return zip;
    }

    public static void share(Context context, File zip) {
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".FileProvider", zip);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, "Kıyametin Öncüleri başlatıcı logları");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(Intent.createChooser(intent, "Logları paylaş"));
    }

    /** Uygulamanın kendi logcat kaydı (önceki çöken süreç dahil, aynı UID). */
    private static String readLogcat() {
        StringBuilder sb = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "threadtime", "-t", "5000"});
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
            }
        }
        catch (Exception e) {
            sb.append("logcat okunamadı: ").append(e);
        }
        return sb.toString();
    }
}
