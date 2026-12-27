package dev.cld.menu.dock;

import java.nio.ByteBuffer;
import java.util.Locale;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.macosx.ObjCRuntime;

// Иконка приложения в Dock на macOS через objc_msgSend из LWJGL, как ванильный MacosUtil, но без AWT.
// Вызывать только из главного потока. На других системах ничего не делает.
// Копия этого файла лежит в earlywindow (пакет dev.cld.earlywindow), менять обе.
public final class MacDock {
    public static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

    private static boolean ready, broken, logged;
    private static long send, push, pop;

    private MacDock() {}

    // png == null вернёт обычную иконку java
    public static boolean set(byte[] png) {
        if (!MAC || broken) return false;
        try {
            init();
            long pool = push != 0 ? JNI.invokeP(push) : 0;
            try {
                long img = 0;
                if (png != null) {
                    ByteBuffer buf = MemoryUtil.memAlloc(png.length);
                    long data;
                    try {
                        buf.put(png).flip();
                        data = msg(msg(cls("NSData"), "alloc"), "initWithBytes:length:", MemoryUtil.memAddress(buf), png.length);
                    } finally {
                        MemoryUtil.memFree(buf);
                    }
                    if (data == 0) return false;
                    img = msg(msg(cls("NSImage"), "alloc"), "initWithData:", data);
                    msg(data, "release");
                    if (img == 0) return false;
                }
                long app = msg(cls("NSApplication"), "sharedApplication");
                msg(app, "setApplicationIconImage:", img);
                if (img != 0) msg(img, "release");
                if (!logged) {
                    logged = true;
                    System.out.println("[cld dock] icon on");
                }
                return true;
            } finally {
                if (pool != 0 && pop != 0) JNI.invokePV(pool, pop);
            }
        } catch (Throwable t) {
            broken = true;
            System.err.println("[cld dock] icon off: " + t);
            return false;
        }
    }

    private static void init() {
        if (ready) return;
        SharedLibrary lib = ObjCRuntime.getLibrary();
        send = lib.getFunctionAddress("objc_msgSend");
        push = lib.getFunctionAddress("objc_autoreleasePoolPush");
        pop = lib.getFunctionAddress("objc_autoreleasePoolPop");
        if (send == 0) throw new IllegalStateException("no objc_msgSend");
        ready = true;
    }

    private static long cls(String name) {
        return ObjCRuntime.objc_getClass(name);
    }

    private static long msg(long self, String sel) {
        return JNI.invokePPP(self, ObjCRuntime.sel_getUid(sel), send);
    }

    private static long msg(long self, String sel, long a) {
        return JNI.invokePPPP(self, ObjCRuntime.sel_getUid(sel), a, send);
    }

    private static long msg(long self, String sel, long a, long b) {
        return JNI.invokePPPPP(self, ObjCRuntime.sel_getUid(sel), a, b, send);
    }
}
