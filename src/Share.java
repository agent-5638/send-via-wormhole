// SPDX-License-Identifier: GPL-3.0-only
package io.github.agent5638.wormholeshare;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.widget.Toast;
import java.io.*;
import java.util.UUID;

public final class Share extends Activity {
    private static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String RUN = "com.termux.RUN_COMMAND";
    private static final String SEND =
        "set -eu\n" +
        "if [ ! -r \"$1\" ]; then echo 'Run termux-setup-storage first.'; exit 1; fi\n" +
        "trap 'rm -f -- \"$1\"; rmdir -- \"$(dirname -- \"$1\")\" 2>/dev/null || :' EXIT\n" +
        "wormhole-rs send \"$1\"";
    private Uri source;
    private String name;
    private volatile boolean cancelled;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent share = getIntent();
        if (Intent.ACTION_SEND.equals(share.getAction())) {
            source = share.getParcelableExtra(Intent.EXTRA_STREAM);
            if (source == null && share.getClipData() != null && share.getClipData().getItemCount() == 1)
                source = share.getClipData().getItemAt(0).getUri();
        }
        if (source == null || !"content".equals(source.getScheme())) {
            fail("Share one file from a file manager or gallery.");
            return;
        }
        new Thread(() -> {
            name = displayName();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this).setTitle("Send via Wormhole")
                    .setMessage(name + "\n\nCopy temporarily to Downloads and start wormhole-rs in Termux?")
                    .setNegativeButton("Cancel", (d, w) -> finish())
                    .setOnCancelListener(d -> finish())
                    .setPositiveButton("Send", (d, w) -> {
                        if (checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED) copy();
                        else requestPermissions(new String[]{PERMISSION}, 1);
                    }).show();
            });
        }).start();
    }

    private String displayName() {
        try (Cursor c = getContentResolver().query(source,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                String s = c.getString(0).replaceAll("[^\\p{L}\\p{N} ._()-]", "_").trim();
                if (!s.isEmpty() && !s.startsWith(".") && s.length() <= 80) return s;
            }
        } catch (RuntimeException ignored) { }
        return "shared-file";
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code == 1 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) copy();
        else fail("Install Termux and grant Send via Wormhole permission to run Termux commands.");
    }

    private void copy() {
        AlertDialog progress = new AlertDialog.Builder(this).setMessage("Copying " + name)
            .setOnCancelListener(d -> { cancelled = true; finish(); })
            .setNegativeButton("Cancel", (d, w) -> { cancelled = true; finish(); }).show();
        new Thread(() -> {
            Uri target = null;
            try {
                String folder = "Download/Wormhole/" + UUID.randomUUID() + "/";
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                target = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) throw new IOException("Cannot create temporary file");
                try (InputStream in = getContentResolver().openInputStream(source);
                     OutputStream out = getContentResolver().openOutputStream(target)) {
                    if (in == null || out == null) throw new IOException("Cannot open file");
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) != -1;) {
                        if (cancelled) throw new InterruptedIOException();
                        out.write(buf, 0, n);
                    }
                }
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                if (getContentResolver().update(target, values, null, null) != 1)
                    throw new IOException("Cannot publish temporary file");
                String path;
                try (Cursor c = getContentResolver().query(target,
                        new String[]{MediaStore.MediaColumns.DATA}, null, null, null)) {
                    if (c == null || !c.moveToFirst() || c.isNull(0)) throw new IOException("Missing file path");
                    path = c.getString(0);
                }
                if (!path.contains("/" + folder)) throw new IOException("Unexpected download location");
                Uri staged = target;
                runOnUiThread(() -> {
                    progress.dismiss();
                    if (cancelled || isFinishing() || isDestroyed()) { remove(staged); return; }
                    launch(path, staged);
                });
            } catch (Exception e) {
                remove(target);
                runOnUiThread(() -> {
                    progress.dismiss();
                    if (!cancelled) fail("Copy failed. " + e.getMessage());
                });
            }
        }).start();
    }

    private void launch(String path, Uri staged) {
        Intent cmd = new Intent(RUN).setClassName("com.termux", "com.termux.app.RunCommandService")
            .putExtra(RUN + "_PATH", "/data/data/com.termux/files/usr/bin/bash")
            .putExtra(RUN + "_ARGUMENTS", new String[]{"-c", SEND, "wormhole-share", path})
            .putExtra(RUN + "_BACKGROUND", false)
            .putExtra(RUN + "_SESSION_ACTION", "0");
        try {
            if (startService(cmd) == null) throw new IllegalStateException();
            finish();
        } catch (RuntimeException e) {
            remove(staged);
            fail("Cannot start Termux. Check installation and command permission.");
        }
    }

    private void remove(Uri uri) {
        if (uri != null) try { getContentResolver().delete(uri, null, null); }
        catch (RuntimeException ignored) { }
    }

    private void fail(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override protected void onDestroy() {
        cancelled = true;
        super.onDestroy();
    }
}
