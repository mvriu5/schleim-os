package de.schleimos.tv;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Offline preflight of a single uploaded release. Never loads code or installs the file. */
final class UpdateCheck {
    static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String INVALID = "APK beschädigt, inkompatibel oder Signatur ungültig.";

    private UpdateCheck() {}

    // Called on the paired remote's worker thread, never the main thread.
    static String verify(Context context, byte[] apk) {
        if (apk == null || apk.length == 0 || apk.length > MAX_BYTES)
            return "Bitte eine APK mit höchstens 8 MiB auswählen.";

        File file = null;
        try {
            file = File.createTempFile("schleim-update-", ".apk", context.getCacheDir());
            try (FileOutputStream stream = new FileOutputStream(file)) {
                stream.write(apk);
            }
            if (!singleApk(file)) return INVALID;
            return check(context, file);
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException e) {
            return "Die APK konnte nicht geprüft werden.";
        } finally {
            if (file != null && !file.delete()) file.deleteOnExit();
        }
    }

    // Reject malformed or unusually large manifest/resources before PackageManager parses them.
    private static boolean singleApk(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry manifest = zip.getEntry("AndroidManifest.xml");
            ZipEntry resources = zip.getEntry("resources.arsc");
            return manifest != null && manifest.getSize() > 0 && manifest.getSize() <= 1024 * 1024
                && resources != null && resources.getSize() > 0 && resources.getSize() <= MAX_BYTES
                && zip.getEntry("classes.dex") != null;
        }
    }

    @SuppressWarnings("deprecation")
    private static String check(Context context, File file) throws PackageManager.NameNotFoundException {
        PackageManager manager = context.getPackageManager();
        // Android 9's getPackageArchiveInfo triggers certificate verification with
        // GET_SIGNATURES. Also request SigningInfo to compare the actual current signer.
        int flags = PackageManager.GET_SIGNATURES | PackageManager.GET_PERMISSIONS;
        if (Build.VERSION.SDK_INT >= 28) flags |= PackageManager.GET_SIGNING_CERTIFICATES;
        PackageInfo candidate = manager.getPackageArchiveInfo(file.getPath(), flags);
        if (candidate == null || candidate.applicationInfo == null) return INVALID;
        if (!context.getPackageName().equals(candidate.packageName))
            return "Die APK gehört nicht zu SchleimOS.";
        PackageInfo installed = manager.getPackageInfo(context.getPackageName(), flags);
        Signature trusted = signer(installed);
        if (trusted == null || !trusted.equals(signer(candidate)))
            return "Die Signatur passt nicht zum installierten SchleimOS.";
        if (candidate.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT)
            return "Die APK benötigt eine neuere Android-Version.";

        long current = version(installed), incoming = version(candidate);
        if (incoming < current) return "Signatur stimmt. Build " + incoming
            + " ist älter als der installierte Build " + current + ".";
        if (incoming == current) return "Signatur stimmt. Build " + current + " ist bereits installiert.";
        String result = "Signatur stimmt. Build " + incoming + " ist neuer als Build " + current + ".";
        if (candidate.requestedPermissions != null) {
            for (String p : candidate.requestedPermissions) {
                if (installed.requestedPermissions == null || !Arrays.asList(installed.requestedPermissions).contains(p))
                    return result + " Achtung, die APK fordert zusätzliche Berechtigungen an.";
            }
        }
        return result;
    }

    @SuppressWarnings("deprecation")
    private static long version(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static Signature signer(PackageInfo info) {
        // This project signs releases with a single key. Do not accept an old
        // signing certificate from a lineage or a partial multi-signer match.
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return null;
            Signature[] history = info.signingInfo.getSigningCertificateHistory();
            return history == null || history.length == 0 ? null : history[history.length - 1];
        }
        return info.signatures != null && info.signatures.length == 1 ? info.signatures[0] : null;
    }
}
