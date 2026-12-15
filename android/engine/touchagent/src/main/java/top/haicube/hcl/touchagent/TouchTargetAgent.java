package top.haicube.hcl.touchagent;

import java.io.File;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;

/**
 * Reads the crosshair target of vanilla Minecraft 1.8.9 and writes it in the
 * format HCL's TapTargetFile already understands. Vanilla has no mod API, but
 * Java agents can see the game's classes: the singleton Minecraft instance
 * (obfuscated class ave, static field S) holds objectMouseOver (field s), whose
 * entityHit (field d of auh) is null unless the crosshair is on an entity.
 *
 * The launcher already sets MILLIDA_TOUCH_TARGET and maps the same file for
 * short taps. This agent only observes; it never changes game state.
 */
public final class TouchTargetAgent {
    private static final byte[] MAGIC = {'M', 'T', 'T', '1'};
    private static final int SIZE = 16;
    private static final long WAIT_FOR_CLIENT_MS = 60_000L;
    private static final long POLL_MS = 50L;

    private TouchTargetAgent() {
    }

    public static void premain(String agentArgs) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                poll();
            }
        }, "hcl-touch-target");
        thread.setDaemon(true);
        thread.start();
    }

    private static void poll() {
        String path = System.getenv("MILLIDA_TOUCH_TARGET");
        if (path == null || path.isEmpty()) {
            return;
        }
        waitForGame();

        File file = new File(path);
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }

        RandomAccessFile output = null;
        Class<?> minecraftClass = null;
        Field singletonField = null;
        Field targetField = null;
        Field entityField = null;
        while (true) {
            try {
                if (minecraftClass == null) {
                    minecraftClass = Class.forName("ave", false, ClassLoader.getSystemClassLoader());
                    singletonField = minecraftClass.getDeclaredField("S");
                    singletonField.setAccessible(true);
                    targetField = minecraftClass.getDeclaredField("s");
                    targetField.setAccessible(true);
                    entityField = targetField.getType().getDeclaredField("d");
                    entityField.setAccessible(true);
                }
                if (output == null) {
                    output = new RandomAccessFile(file, "rw");
                    output.setLength(SIZE);
                }

                boolean hitEntity = false;
                Object game = singletonField.get(null);
                if (game != null) {
                    Object target = targetField.get(game);
                    if (target != null) {
                        hitEntity = entityField.get(target) != null;
                    }
                }
                write(output, hitEntity);
            } catch (Throwable ignored) {
                // The game is still loading or the class names do not match.
                // Retry; Minecraft 1.8.9 is only mapped when it is fully started.
            }
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException interrupted) {
                return;
            }
        }
    }

    /**
     * Minecraft's main thread is renamed to "Client thread" before it creates
     * the Minecraft instance. Waiting for it keeps us from forcing class
     * initialization on the agent's thread while the game is setting up.
     */
    private static void waitForGame() {
        long started = System.currentTimeMillis();
        while (true) {
            try {
                for (Thread thread : Thread.getAllStackTraces().keySet()) {
                    if ("Client thread".equals(thread.getName())) {
                        Thread.sleep(500L);
                        return;
                    }
                }
            } catch (Throwable ignored) {
                // Thread enumeration can fail; fall through to the timeout.
            }
            if (System.currentTimeMillis() - started > WAIT_FOR_CLIENT_MS) {
                return;
            }
            try {
                Thread.sleep(200L);
            } catch (InterruptedException interrupted) {
                return;
            }
        }
    }

    /** Same 16-byte layout as TapTargetCodec in HCL. */
    private static void write(RandomAccessFile output, boolean hitEntity) throws Exception {
        byte[] bytes = new byte[SIZE];
        System.arraycopy(MAGIC, 0, bytes, 0, MAGIC.length);
        int code = hitEntity ? 2 : 0; // TapTarget.ENTITY : NONE
        bytes[4] = (byte) code;
        bytes[5] = (byte) (code ^ 0xFF);
        long stamp = System.currentTimeMillis();
        for (int i = 0; i < 8; i++) {
            bytes[8 + i] = (byte) (stamp >>> (56 - 8 * i));
        }
        output.seek(0);
        output.write(bytes);
    }
}
