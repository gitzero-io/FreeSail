package app.freesail.tv.install;

import android.os.ParcelFileDescriptor;

/** The part of an install that runs with Shizuku's rights (ShellInstaller). Each answer is what Android's own tool printed. */
interface IShellInstaller {
    /** Shizuku calls this (its fixed number) when the helper must end. */
    void destroy() = 16777114;
    String create(long size, int userId, String installer) = 1;
    String write(int sessionId, long size, in ParcelFileDescriptor apk) = 2;
    String commit(int sessionId) = 3;
    String abandon(int sessionId) = 4;
}
