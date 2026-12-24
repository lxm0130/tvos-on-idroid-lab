// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lab.tvdrop;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * TV Drop 2.0 — PC-free standalone tvOS IPA installer & manager for iDroid.
 * Talks directly to local adbd (default 127.0.0.1:5555) using built-in AdbClient
 * and patches launchd.plist directly on-device using Bplist.
 */
public class Main extends Activity {
    private static final String CONF = "root/System/Library/xpc/launchd.plist";
    private static final String BOX = "root/usr/libexec/TVDropInbox";
    private static final String TOOL = "root/usr/libexec/TVDropInstall";
    private static final String LOG = "root/private/var/tmp/TVDropInstall.log";
    private static final String BAK = CONF + ".tvdropbak";
    private static final String DAEMON_KEY = "/System/Library/LaunchDaemons/dev.lab.tvdrop.plist";
    private static final long MAX_BYTES = 536870912L; // 512 MiB
    private static final String PREFS = "tvdrop_prefs";

    private static final int BG_DARK = 0xff0d1522;
    private static final int BG_CARD = 0xff162235;
    private static final int ACCENT = 0xff65e2c1;
    private static final int ACCENT_DARK = 0xff0e1f2d;
    private static final int TEXT_MAIN = 0xffffffff;
    private static final int TEXT_SUB = 0xff9fb4cc;
    private static final int TEXT_OK = 0xff65e2c1;
    private static final int TEXT_ERR = 0xffff7a8a;
    private static final int BTN_SEC = 0xff22344d;

    private File stage, job, result;
    private EditText addrInput;
    private TextView connStatus, pkgStatus, progressLog;
    private Button btnConnect, btnQuickPick, btnPick, btnInstall, btnApps, btnRestore, btnLogs, btnLegacyPc;
    private CheckBox chkSkipPlugins, chkOverwrite;
    private String selectedBundleId;
    private boolean busy;

    private int dp(int n) {
        return (int) (n * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundBg(BG_CARD, 16));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        parent.addView(c, lp);
        return c;
    }

    private TextView label(LinearLayout p, String text, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(6);
        p.addView(t, lp);
        return t;
    }

    private Button makeBtn(LinearLayout p, String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(null, primary ? Typeface.BOLD : Typeface.NORMAL);
        b.setTextColor(primary ? ACCENT_DARK : TEXT_MAIN);
        b.setBackgroundTintList(ColorStateList.valueOf(primary ? ACCENT : BTN_SEC));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(4);
        p.addView(b, lp);
        return b;
    }

    private String getAddr() {
        String s = addrInput.getText().toString().trim();
        if (s.isEmpty()) s = "127.0.0.1:5555";
        return s;
    }

    private void saveAddr(String s) {
        getSharedPreferences(PREFS, 0).edit().putString("adb_addr", s).apply();
    }

    private void setBusy(boolean b) {
        busy = b;
        runOnUiThread(() -> {
            btnConnect.setEnabled(!b);
            btnQuickPick.setEnabled(!b);
            btnPick.setEnabled(!b);
            btnInstall.setEnabled(!b && stage.isFile() && selectedBundleId != null);
            btnApps.setEnabled(!b);
            btnRestore.setEnabled(!b);
            btnLogs.setEnabled(!b);
            btnLegacyPc.setEnabled(!b);
        });
    }

    private void appendLog(String msg) {
        runOnUiThread(() -> {
            String cur = progressLog.getText().toString();
            if (cur.length() > 6000) {
                cur = cur.substring(cur.length() - 4000);
            }
            String next = cur.isEmpty() ? msg : (cur + "\n" + msg);
            progressLog.setText(next);
        });
    }

    private void setConnText(String msg, boolean ok) {
        runOnUiThread(() -> {
            connStatus.setText(msg);
            connStatus.setTextColor(ok ? TEXT_OK : TEXT_ERR);
        });
    }

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        File root = getFilesDir();
        stage = new File(root, "stage");
        job = new File(root, "job.ipa");
        result = new File(root, "result");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG_DARK);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(42), dp(18), dp(36));
        scroll.addView(body);
        setContentView(scroll);

        // Header
        label(body, "TV DROP   /   2.0", 13, ACCENT, true);
        label(body, "免电脑安装到 tvOS", 27, TEXT_MAIN, true);
        label(body, "内置本机 ADB 客户端与 bplist 补丁引擎，直接连接 127.0.0.1:5555 独立安装与管理应用。", 13, TEXT_SUB, false);

        // Card 1: Connection
        LinearLayout connCard = card(body);
        label(connCard, "本机 ADB 连接", 15, TEXT_MAIN, true);
        addrInput = new EditText(this);
        addrInput.setSingleLine(true);
        addrInput.setTextColor(TEXT_MAIN);
        addrInput.setHintTextColor(0xff6b829e);
        addrInput.setHint("127.0.0.1:5555");
        addrInput.setBackground(roundBg(0xff0f1928, 10));
        addrInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        SharedPreferences prefs = getSharedPreferences(PREFS, 0);
        addrInput.setText(prefs.getString("adb_addr", "127.0.0.1:5555"));
        connCard.addView(addrInput, new LinearLayout.LayoutParams(-1, -2));
        connStatus = label(connCard, "未检测连接 · 点击下方按钮测试", 13, TEXT_SUB, false);
        btnConnect = makeBtn(connCard, "连接并检测 iDroid", false);

        // Card 2: IPA Install
        LinearLayout instCard = card(body);
        label(instCard, "安装 / 更新 IPA", 15, TEXT_MAIN, true);
        btnQuickPick = makeBtn(instCard, "扫描 Download 选包（推荐 · 防卡死）", true);
        btnPick = makeBtn(instCard, "使用系统文件选择器选包（备用）", false);
        pkgStatus = label(instCard, "尚未选择安装包（支持未加密单架构 ARM64 tvOS 包，上限 512 MiB）", 13, TEXT_SUB, false);

        chkSkipPlugins = new CheckBox(this);
        chkSkipPlugins.setText("忽略 PlugIns/ 与 Watch/ 扩展目录（便于测试复杂包）");
        chkSkipPlugins.setTextColor(TEXT_SUB);
        chkSkipPlugins.setTextSize(13);
        chkSkipPlugins.setChecked(true);
        instCard.addView(chkSkipPlugins);

        chkOverwrite = new CheckBox(this);
        chkOverwrite.setText("允许覆盖更新同名应用（自动备份旧包，失败回滚）");
        chkOverwrite.setTextColor(TEXT_SUB);
        chkOverwrite.setTextSize(13);
        chkOverwrite.setChecked(false);
        instCard.addView(chkOverwrite);

        btnInstall = makeBtn(instCard, "本机直接安装到 tvOS", true);
        btnInstall.setVisibility(View.GONE);

        // Card 3: Tools
        LinearLayout toolCard = card(body);
        label(toolCard, "应用管理与诊断", 15, TEXT_MAIN, true);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        toolCard.addView(row);

        btnApps = makeBtn(row, "已装应用", false);
        btnRestore = makeBtn(row, "恢复启动配置", false);
        LinearLayout.LayoutParams rlp1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        rlp1.rightMargin = dp(6);
        btnApps.setLayoutParams(rlp1);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        rlp2.leftMargin = dp(6);
        btnRestore.setLayoutParams(rlp2);

        btnLogs = makeBtn(toolCard, "查看诊断日志（TVDrop / ikernel / Kodi）", false);
        btnLegacyPc = makeBtn(toolCard, "旧版兼容：提交给电脑助手 (job.ipa)", false);

        // Log output card
        LinearLayout logCard = card(body);
        label(logCard, "执行记录", 14, TEXT_MAIN, true);
        progressLog = new TextView(this);
        progressLog.setTextSize(12);
        progressLog.setTypeface(Typeface.MONOSPACE);
        progressLog.setTextColor(0xffcde3ff);
        progressLog.setText("就绪。内置助手: " + (hasBundledTool() ? "已打包 (TVDropInstall)" : "缺失"));
        progressLog.setTextIsSelectable(true);
        logCard.addView(progressLog);

        // Listeners
        btnConnect.setOnClickListener(v -> testConnection());
        btnQuickPick.setOnClickListener(v -> quickPickIpa());
        btnPick.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 42));
        btnInstall.setOnClickListener(v -> installStandalone());
        btnApps.setOnClickListener(v -> listInstalledApps());
        btnRestore.setOnClickListener(v -> confirmRestore());
        btnLogs.setOnClickListener(v -> showLogsMenu());
        btnLegacyPc.setOnClickListener(v -> submitLegacyPc());

        // Auto-check connection on launch
        testConnection();
    }

    private boolean hasBundledTool() {
        try (InputStream in = getAssets().open("TVDropInstall")) {
            return in.read() >= 0;
        } catch (IOException e) {
            return false;
        }
    }

    private byte[] readBundledTool() throws IOException {
        try (InputStream in = getAssets().open("TVDropInstall");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            copy(in, out, 16 * 1024 * 1024);
            return out.toByteArray();
        }
    }

    private AdbClient openAdb() throws Exception {
        String addr = getAddr();
        saveAddr(addr);
        int colon = addr.lastIndexOf(':');
        String host = colon > 0 ? addr.substring(0, colon) : addr;
        int port = colon > 0 ? Integer.parseInt(addr.substring(colon + 1)) : 5555;
        return AdbClient.connect(host, port, getFilesDir(), 25000, msg -> {
            setConnText(msg, false);
            appendLog(msg);
        });
    }

    private String runTv(AdbClient adb, String cmd) throws IOException {
        return adb.shell("run-as dev.idroid.panel sh -c 'cd files/tv && " + cmd + "'").text()
                .replace("\r\n", "\n");
    }

    private void testConnection() {
        if (busy) return;
        setBusy(true);
        setConnText("正在连接 " + getAddr() + " …", true);
        new Thread(() -> {
            try (AdbClient adb = openAdb()) {
                String serial = adb.shell("getprop ro.serialno").text().trim();
                String runAs = adb.shell("run-as dev.idroid.panel id").text().trim();
                String plist = runTv(adb, "ls -l " + CONF + " 2>&1").trim();
                boolean hasBak = runTv(adb, "if test -f " + BAK + "; then echo YES; fi").trim().equals("YES");
                boolean ok = runAs.contains("uid=") && plist.contains("launchd.plist");
                String msg = ok
                        ? "已连接 · " + serial + " · iDroid 就绪" + (hasBak ? "（检测到未恢复备份！）" : "")
                        : "ADB 已连上 (" + serial + ")，但 iDroid run-as 异常: " + runAs;
                setConnText(msg, ok && !hasBak);
                appendLog("[连接] " + msg);
            } catch (Exception e) {
                setConnText("连接失败：" + e.getMessage() + "\n请确认无线调试已开启且端口为 " + getAddr(), false);
                appendLog("[连接失败] " + e.getMessage());
            } finally {
                setBusy(false);
            }
        }).start();
    }

    private void quickPickIpa() {
        if (busy) return;
        setBusy(true);
        appendLog("[选包] 正在扫描 /sdcard/Download 下的 .ipa 文件…");
        new Thread(() -> {
            try (AdbClient adb = openAdb()) {
                String out = adb.shell(
                        "find /sdcard/Download /sdcard/Documents -maxdepth 3 -type f -iname '*.ipa' 2>/dev/null | sort")
                        .text().replace("\r\n", "\n").trim();
                if (out.isEmpty()) {
                    runOnUiThread(() -> {
                        pkgStatus.setText("在 /sdcard/Download 与 /sdcard/Documents 未找到 .ipa 文件");
                        pkgStatus.setTextColor(TEXT_ERR);
                        setBusy(false);
                    });
                    appendLog("[选包] 未找到 .ipa 文件");
                    return;
                }
                String[] paths = out.split("\\n");
                String[] labels = new String[paths.length];
                for (int i = 0; i < paths.length; i++) {
                    String p = paths[i].trim();
                    paths[i] = p;
                    int idx = p.lastIndexOf('/');
                    labels[i] = idx >= 0 ? p.substring(idx + 1) + "\n" + p : p;
                }
                runOnUiThread(() -> {
                    setBusy(false);
                    new AlertDialog.Builder(this)
                            .setTitle("选择 IPA 文件（内置高速选择）")
                            .setItems(labels, (d, which) -> loadIpaViaAdb(paths[which]))
                            .setNegativeButton("取消", null)
                            .show();
                });
            } catch (Exception e) {
                appendLog("[选包扫描失败] " + e.getMessage());
                runOnUiThread(() -> {
                    pkgStatus.setText("扫描失败：" + e.getMessage());
                    pkgStatus.setTextColor(TEXT_ERR);
                    setBusy(false);
                });
            }
        }).start();
    }

    private void loadIpaViaAdb(String remotePath) {
        if (busy) return;
        setBusy(true);
        btnInstall.setVisibility(View.GONE);
        selectedBundleId = null;
        String safe = "'" + remotePath.replace("'", "'\\''") + "'";
        runOnUiThread(() -> {
            pkgStatus.setText("正在读取 " + remotePath + " …");
            pkgStatus.setTextColor(TEXT_SUB);
        });
        new Thread(() -> {
            try (AdbClient adb = openAdb()) {
                String szStr = adb.shell("wc -c < " + safe).text().trim();
                long sz = Long.parseLong(szStr.replaceAll("[^0-9]", ""));
                check(sz > 0 && sz <= MAX_BYTES, "文件大小超出限制: " + formatMb(sz));
                String b64 = adb.shell("base64 " + safe, null, 240000).text().replaceAll("\\s+", "");
                byte[] raw = Base64.getDecoder().decode(b64);
                check(raw.length == sz, "读取长度不一致");
                try (FileOutputStream out = new FileOutputStream(stage)) {
                    out.write(raw);
                }
                boolean skipPlugins = chkSkipPlugins.isChecked();
                InspectInfo info = inspect(stage, skipPlugins);
                selectedBundleId = info.bundleId;
                String text = info.name + "  (" + info.bundleId + ")\n"
                        + "版本 " + info.version + " · tvOS / ARM64 · " + formatMb(stage.length())
                        + (info.hasPlugins ? "\n⚠ 包含 PlugIns/（安装时将" + (skipPlugins ? "跳过" : "拦截") + "）" : "");
                runOnUiThread(() -> {
                    pkgStatus.setText(text);
                    pkgStatus.setTextColor(TEXT_OK);
                    btnInstall.setVisibility(View.VISIBLE);
                    setBusy(false);
                });
                appendLog("[选包] " + info.bundleId + " (" + formatMb(stage.length()) + ") ← " + remotePath);
            } catch (Exception e) {
                stage.delete();
                appendLog("[读取失败] " + e.getMessage());
                runOnUiThread(() -> {
                    pkgStatus.setText("读取或检查未通过：" + e.getMessage());
                    pkgStatus.setTextColor(TEXT_ERR);
                    setBusy(false);
                });
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int r, int code, Intent data) {
        super.onActivityResult(r, code, data);
        if (r != 42 || code != RESULT_OK || data == null || data.getData() == null) return;
        setBusy(true);
        btnInstall.setVisibility(View.GONE);
        selectedBundleId = null;
        pkgStatus.setText("正在读取并检查安装包…");
        boolean skipPlugins = chkSkipPlugins.isChecked();
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(data.getData());
                 OutputStream out = new FileOutputStream(stage)) {
                copy(in, out, MAX_BYTES);
            } catch (Exception e) {
                stage.delete();
                runOnUiThread(() -> {
                    pkgStatus.setText("读取失败：" + e.getMessage());
                    setBusy(false);
                });
                return;
            }
            try {
                InspectInfo info = inspect(stage, skipPlugins);
                selectedBundleId = info.bundleId;
                String text = info.name + "  (" + info.bundleId + ")\n"
                        + "版本 " + info.version + " · tvOS / ARM64 · " + formatMb(stage.length())
                        + (info.hasPlugins ? "\n⚠ 包含 PlugIns/（安装时将" + (skipPlugins ? "跳过" : "拦截") + "）" : "");
                runOnUiThread(() -> {
                    pkgStatus.setText(text);
                    pkgStatus.setTextColor(TEXT_OK);
                    btnInstall.setVisibility(View.VISIBLE);
                    setBusy(false);
                });
                appendLog("[选包] " + info.bundleId + " (" + formatMb(stage.length()) + ")");
            } catch (Exception e) {
                stage.delete();
                runOnUiThread(() -> {
                    pkgStatus.setText("检查未通过：" + e.getMessage());
                    pkgStatus.setTextColor(TEXT_ERR);
                    setBusy(false);
                });
                appendLog("[检查失败] " + e.getMessage());
            }
        }).start();
    }

    private void installStandalone() {
        if (busy || !stage.isFile() || selectedBundleId == null) return;
        final String targetId = selectedBundleId;
        final boolean skipPlugins = chkSkipPlugins.isChecked();
        final boolean allowOverwrite = chkOverwrite.isChecked();
        setBusy(true);
        appendLog("=== 开始本机安装: " + targetId + " ===");

        new Thread(() -> {
            File tarFile = new File(getCacheDir(), "tvdrop_pkg.tar");
            boolean needRestore = false;
            byte[] originalPlist = null;
            String origSha = null;
            try {
                if (!hasBundledTool()) {
                    throw new IOException("APK 未内置 TVDropInstall，请使用 Zig 编译后重新打包");
                }
                appendLog("1/7 打包应用内容到临时 TAR…");
                writeTarFromIpa(stage, tarFile, skipPlugins);
                appendLog("    TAR 大小: " + formatMb(tarFile.length()));

                appendLog("2/7 连接本机 ADB (" + getAddr() + ")…");
                try (AdbClient adb = openAdb()) {
                    String preCheck = runTv(adb,
                            "if test -e " + BAK + " || test -e " + BOX + " || test -e " + TOOL + "; then echo DIRTY; fi").trim();
                    if (preCheck.contains("DIRTY")) {
                        throw new IOException("检测到上次残留文件，请先点击「恢复启动配置」");
                    }

                    appendLog("3/7 读取并备份 launchd.plist…");
                    String b64Orig = runTv(adb, "base64 " + CONF).replaceAll("\\s+", "");
                    originalPlist = Base64.getDecoder().decode(b64Orig);
                    origSha = sha256(originalPlist);
                    String remoteSha = runTv(adb, "sha256sum " + CONF).trim();
                    if (!remoteSha.startsWith(origSha)) {
                        throw new IOException("launchd.plist 读取校验不一致");
                    }
                    byte[] patchedPlist = Bplist.injectLaunchDaemon(originalPlist, DAEMON_KEY, TOOL.substring(4), LOG.substring(4));
                    byte[] toolBytes = readBundledTool();

                    runTv(adb, "cp -p " + CONF + " " + BAK + " && mkdir -p " + BOX);
                    needRestore = true;

                    appendLog("4/7 推送应用包到 iDroid (" + formatMb(tarFile.length()) + ")…");
                    long tarB64Len = ((tarFile.length() + 2L) / 3L) * 4L;
                    try (FileInputStream tin = new FileInputStream(tarFile)) {
                        adb.shellStreamBase64(
                                "run-as dev.idroid.panel sh -c 'cd files/tv/" + BOX + " && head -c " + tarB64Len + " | base64 -d | tar -xf -'",
                                tin, 96 * 1024, 240000);
                    }
                    if (allowOverwrite) {
                        runTv(adb, "touch " + BOX + "/.overwrite");
                    }

                    appendLog("5/7 写入 TVDropInstall 并更新启动配置…");
                    putVerified(adb, TOOL, toolBytes, "755");
                    putVerified(adb, CONF + ".tvdrop", patchedPlist, "644");
                    runTv(adb, "mv " + CONF + ".tvdrop " + CONF);

                    appendLog("6/7 重启 iDroid 并等待注册…");
                    rebootIdroid(adb);

                    String installLog = "";
                    for (int i = 0; i < 45; i++) {
                        Thread.sleep(1000);
                        installLog = runTv(adb, "cat " + LOG + " 2>/dev/null || true");
                        if (installLog.contains("REGISTERED ")
                                || installLog.contains("EXISTS")
                                || installLog.contains("OCCUPIED")
                                || installLog.contains("rollback")) {
                            break;
                        }
                    }
                    appendLog("--- TVDropInstall 日志 ---\n" + installLog.trim());

                    String summary;
                    if (installLog.contains("REGISTERED " + targetId)) {
                        summary = "✓ 已注册 " + targetId + "！返回 tvOS 主屏幕打开即可。";
                    } else if (installLog.contains("EXISTS") || installLog.contains("OCCUPIED")) {
                        summary = "已有同名应用未覆盖（如需覆盖请勾选「允许覆盖更新」）。";
                    } else {
                        summary = "未确认注册，请查看上方 TVDropInstall 日志。";
                    }

                    appendLog("7/7 恢复原始 launchd.plist 并校验 SHA-256…");
                    restoreInternal(adb, originalPlist, origSha);
                    needRestore = false;
                    appendLog(summary);
                    runOnUiThread(() -> {
                        pkgStatus.setText(summary);
                        pkgStatus.setTextColor(summary.startsWith("✓") ? TEXT_OK : TEXT_ERR);
                    });
                }
            } catch (Exception e) {
                appendLog("[错误] " + e.getMessage());
                if (needRestore && originalPlist != null && origSha != null) {
                    appendLog("正在自动恢复 launchd.plist…");
                    try (AdbClient adb = openAdb()) {
                        restoreInternal(adb, originalPlist, origSha);
                    } catch (Exception re) {
                        appendLog("[恢复失败] " + re.getMessage() + " —— 请手动点击「恢复启动配置」");
                    }
                }
                final String errMsg = "安装中止：" + e.getMessage();
                runOnUiThread(() -> {
                    pkgStatus.setText(errMsg);
                    pkgStatus.setTextColor(TEXT_ERR);
                });
            } finally {
                tarFile.delete();
                setBusy(false);
            }
        }).start();
    }

    private void putVerified(AdbClient adb, String path, byte[] data, String mode) throws IOException {
        String expected = sha256(data);
        byte[] b64Bytes = Base64.getEncoder().encode(data);
        byte[] payload = new byte[b64Bytes.length + 1];
        System.arraycopy(b64Bytes, 0, payload, 0, b64Bytes.length);
        payload[b64Bytes.length] = '\n';
        String out = adb.shell(
                "run-as dev.idroid.panel sh -c 'cd files/tv && head -c " + b64Bytes.length + " | base64 -d > " + path
                        + " && chmod " + mode + " " + path + " && sha256sum " + path + "'",
                payload, 180000).text().trim();
        if (!out.startsWith(expected)) {
            throw new IOException("文件校验失败: " + path + " (" + out + ")");
        }
    }

    private void rebootIdroid(AdbClient adb) throws IOException, InterruptedException {
        adb.shell("am force-stop dev.idroid.panel");
        Thread.sleep(1000);
        adb.shell("am start -W -n dev.idroid.panel/.MainActivity");
    }

    private void restoreInternal(AdbClient adb, byte[] expectedOrig, String origSha)
            throws IOException, InterruptedException {
        adb.shell("am force-stop dev.idroid.panel");
        runTv(adb, "if test -f " + BAK + "; then mv " + BAK + " " + CONF + "; fi"
                + " && rm -f " + TOOL + " " + LOG + " " + CONF + ".tvdrop"
                + " && rm -rf " + BOX);
        String after = runTv(adb, "sha256sum " + CONF).trim();
        if (origSha != null && !after.startsWith(origSha)) {
            throw new IOException("恢复后 SHA-256 不一致: " + after);
        }
        appendLog("已还原 launchd.plist (SHA-256 OK)");
        rebootIdroid(adb);
    }

    private void confirmRestore() {
        new AlertDialog.Builder(this)
                .setTitle("恢复启动配置")
                .setMessage("将从 launchd.plist.tvdropbak 恢复原始配置，清理临时助手文件，并重启 iDroid。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定恢复", (d, w) -> {
                    setBusy(true);
                    new Thread(() -> {
                        try (AdbClient adb = openAdb()) {
                            String hasBak = runTv(adb, "if test -f " + BAK + "; then echo YES; fi").trim();
                            String origSha = null;
                            if (hasBak.equals("YES")) {
                                origSha = runTv(adb, "sha256sum " + BAK).trim().split("\\s+")[0];
                            }
                            restoreInternal(adb, null, origSha);
                            appendLog("✓ 恢复完成");
                        } catch (Exception e) {
                            appendLog("[恢复失败] " + e.getMessage());
                        } finally {
                            setBusy(false);
                        }
                    }).start();
                }).show();
    }

    private void listInstalledApps() {
        setBusy(true);
        new Thread(() -> {
            try (AdbClient adb = openAdb()) {
                String dirs = runTv(adb, "ls root/var/containers/Bundle/Application/ 2>/dev/null || true").trim();
                StringBuilder sb = new StringBuilder();
                if (!dirs.isEmpty()) {
                    for (String uuid : dirs.split("\\s+")) {
                        if (uuid.isEmpty()) continue;
                        String base = "root/var/containers/Bundle/Application/" + uuid;
                        String appName = runTv(adb, "ls " + base + " 2>/dev/null | grep '\\.app$' | head -n 1").trim();
                        if (appName.isEmpty()) continue;
                        String plistPath = base + "/" + appName + "/Info.plist";
                        String b64 = runTv(adb, "base64 " + plistPath + " 2>/dev/null || true").replaceAll("\\s+", "");
                        if (b64.isEmpty()) {
                            sb.append("• ").append(appName).append("\n  ").append(uuid).append("\n\n");
                            continue;
                        }
                        try {
                            Map<String, String> info = IpaPayload.read(Base64.getDecoder().decode(b64));
                            String bid = info != null ? info.get("CFBundleIdentifier") : "unknown";
                            String ver = info != null ? info.get("CFBundleShortVersionString") : "?";
                            String dn = info != null ? (info.get("CFBundleDisplayName") != null
                                    ? info.get("CFBundleDisplayName") : info.get("CFBundleName")) : appName;
                            sb.append("• ").append(dn).append("  v").append(ver).append("\n")
                                    .append("  ").append(bid).append("\n\n");
                        } catch (Exception ex) {
                            sb.append("• ").append(appName).append("\n  ").append(uuid).append("\n\n");
                        }
                    }
                }
                final String out = sb.length() == 0 ? "未检测到已安装的用户应用。" : sb.toString().trim();
                runOnUiThread(() -> showTextDialog("已安装 tvOS 应用", out));
            } catch (Exception e) {
                appendLog("[读取应用失败] " + e.getMessage());
            } finally {
                setBusy(false);
            }
        }).start();
    }

    private void showLogsMenu() {
        String[] items = {"TVDropInstall.log", "ikernel.log（末尾 80 行）", "kodi.log（最近错误与关键行）"};
        new AlertDialog.Builder(this)
                .setTitle("选择日志")
                .setItems(items, (d, which) -> {
                    setBusy(true);
                    new Thread(() -> {
                        try (AdbClient adb = openAdb()) {
                            String text;
                            String title = items[which];
                            if (which == 0) {
                                text = runTv(adb, "cat " + LOG + " 2>/dev/null || echo '(无 TVDropInstall.log)'");
                            } else if (which == 1) {
                                text = runTv(adb, "tail -n 80 ikernel.log 2>/dev/null || echo '(无 ikernel.log)'");
                            } else {
                                text = runTv(adb,
                                        "f=$(find root/var/mobile/Containers/Data/Application -maxdepth 4 -name kodi.log 2>/dev/null | head -n 1); "
                                                + "if test -n \"$f\"; then grep -iE 'error|warning|starting kodi|openfile|event server|jsonrpc|561015905' \"$f\" | tail -n 80; "
                                                + "else echo '(未找到 kodi.log)'; fi");
                            }
                            final String display = text.trim().isEmpty() ? "(空)" : text.trim();
                            runOnUiThread(() -> showTextDialog(title, display));
                        } catch (Exception e) {
                            appendLog("[日志读取失败] " + e.getMessage());
                        } finally {
                            setBusy(false);
                        }
                    }).start();
                }).show();
    }

    private void showTextDialog(String title, String content) {
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(18), dp(14), dp(18), dp(14));
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void submitLegacyPc() {
        if (!stage.isFile()) {
            pkgStatus.setText("请先选择 IPA 文件");
            return;
        }
        result.delete();
        if (stage.renameTo(job)) {
            btnInstall.setVisibility(View.GONE);
            appendLog("[旧版兼容] 已写入 job.ipa，等待电脑端 bridge.py 处理…");
            waitJob();
        } else {
            appendLog("[旧版兼容] 提交失败");
        }
    }

    private void waitJob() {
        if (isDestroyed()) return;
        if (!job.exists()) {
            try {
                if (result.exists()) {
                    appendLog("[电脑助手结果] " + new String(readFileBytes(result), StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {
            }
            return;
        }
        progressLog.postDelayed(this::waitJob, 1500);
    }

    private static final class InspectInfo {
        final String bundleId;
        final String version;
        final String name;
        final boolean hasPlugins;
        InspectInfo(String id, String ver, String name, boolean hasPlugins) {
            this.bundleId = id;
            this.version = ver;
            this.name = name;
            this.hasPlugins = hasPlugins;
        }
    }

    private static InspectInfo inspect(File file, boolean skipPlugins) throws Exception {
        try (ZipFile z = new ZipFile(file)) {
            String root = null;
            boolean hasPlugins = false;
            Enumeration<? extends ZipEntry> entries = z.entries();
            while (entries.hasMoreElements()) {
                String p = entries.nextElement().getName();
                if (p.matches("Payload/[^/]+[.]app/Info[.]plist")) {
                    check(root == null, "包含多个主应用");
                    root = p.substring(0, p.length() - 10);
                }
                if (p.contains(".app/PlugIns/") || p.contains(".app/Watch/")) {
                    hasPlugins = true;
                }
            }
            check(root != null, "没有标准 Payload 应用目录");
            if (hasPlugins && !skipPlugins) {
                throw new IOException("包含 PlugIns/ 或 Watch/ 扩展；可勾选「忽略扩展」继续");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(z.getInputStream(z.getEntry(root + "Info.plist")), out, 2097152);
            Map<String, String> m = IpaPayload.read(out.toByteArray());
            check(m != null, "Info.plist 无效");
            String id = m.get("CFBundleIdentifier");
            String exe = m.get("CFBundleExecutable");
            check(id != null && id.matches("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+")
                    && !id.toLowerCase(Locale.ROOT).startsWith("com.apple."), "无效或保留的 Bundle ID");
            check(exe != null && !exe.contains("/") && z.getEntry(root + exe) != null, "缺少可执行文件");
            try (DataInputStream in = new DataInputStream(z.getInputStream(z.getEntry(root + exe)))) {
                byte[] h = new byte[32];
                in.readFully(h);
                ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
                check(b.getInt(0) == 0xfeedfacf && b.getInt(4) == 0x100000c, "需要单架构 ARM64 包");
                int count = b.getInt(16), size = b.getInt(20);
                check(size >= 8 && size <= 4194304 && count > 0 && count <= size / 8, "Mach-O 头无效");
                byte[] cmds = new byte[size];
                in.readFully(cmds);
                b = ByteBuffer.wrap(cmds).order(ByteOrder.LITTLE_ENDIAN);
                int platform = 0, pos = 0;
                boolean signed = false;
                for (int i = 0; i < count; i++) {
                    int cmd = b.getInt(pos), n = b.getInt(pos + 4);
                    check(n >= 8 && n <= size - pos, "加载命令不完整");
                    if (cmd == 50) platform = b.getInt(pos + 8);
                    if (cmd == 47) platform = 3;
                    if (cmd == 29) signed = true;
                    if (cmd == 44 || cmd == 33) check(b.getInt(pos + 16) == 0, "不支持 FairPlay 加密应用");
                    pos += n;
                }
                check(platform == 3, "不是 Apple TV 真机应用");
                check(signed, "缺少代码签名");
            }
            String ver = m.get("CFBundleShortVersionString");
            String name = m.get("CFBundleDisplayName");
            if (name == null || name.isEmpty()) name = m.get("CFBundleName");
            if (name == null || name.isEmpty()) name = id;
            return new InspectInfo(id, ver != null ? ver : "1.0", name, hasPlugins);
        }
    }

    private static void writeTarFromIpa(File ipaFile, File tarOut, boolean skipPlugins) throws Exception {
        try (ZipFile z = new ZipFile(ipaFile);
             FileOutputStream out = new FileOutputStream(tarOut)) {
            String root = null;
            String exe = null;
            Enumeration<? extends ZipEntry> e0 = z.entries();
            while (e0.hasMoreElements()) {
                String p = e0.nextElement().getName();
                if (p.matches("Payload/[^/]+[.]app/Info[.]plist")) {
                    root = p.substring(0, p.length() - 10);
                    ByteArrayOutputStream infoBuf = new ByteArrayOutputStream();
                    copy(z.getInputStream(z.getEntry(p)), infoBuf, 2097152);
                    Map<String, String> m = IpaPayload.read(infoBuf.toByteArray());
                    if (m != null) exe = m.get("CFBundleExecutable");
                    break;
                }
            }
            check(root != null && exe != null, "无法定位主应用");
            long total = 0;
            Set<String> seen = new HashSet<>();
            Enumeration<? extends ZipEntry> entries = z.entries();
            while (entries.hasMoreElements()) {
                ZipEntry item = entries.nextElement();
                String fn = item.getName();
                if (!fn.startsWith(root) || item.isDirectory()) continue;
                String rel = fn.substring(root.length());
                if (rel.isEmpty() || rel.contains("\\")) continue;
                if (skipPlugins && (rel.startsWith("PlugIns/") || rel.startsWith("Watch/"))) continue;
                if (IpaPayload.sidecar(rel)) continue;
                if (!seen.add(rel)) continue;

                long size = item.getSize();
                check(size >= 0, "条目大小未知: " + rel);
                total += size;
                check(total <= MAX_BYTES, "解压总大小超过 512 MiB");

                boolean exec = rel.equals(exe) || rel.endsWith(".dylib");
                if (!exec && size >= 4) {
                    try (InputStream probe = z.getInputStream(item)) {
                        byte[] m4 = new byte[4];
                        if (probe.read(m4) == 4
                                && (m4[0] & 0xff) == 0xcf && (m4[1] & 0xff) == 0xfa
                                && (m4[2] & 0xff) == 0xed && (m4[3] & 0xff) == 0xfe) {
                            exec = true;
                        }
                    }
                }
                writeTarHeader(out, "Package.app/" + rel, size, exec ? 0755 : 0644);
                try (InputStream in = z.getInputStream(item)) {
                    copy(in, out, size);
                }
                long rem = size % 512;
                if (rem != 0) {
                    out.write(new byte[(int) (512 - rem)]);
                }
            }
            out.write(new byte[1024]); // end-of-archive blocks
        }
    }

    private static void writeTarHeader(OutputStream out, String fullPath, long size, int mode)
            throws IOException {
        byte[] hdr = new byte[512];
        byte[] nameBytes = fullPath.getBytes(StandardCharsets.UTF_8);
        String name = fullPath;
        String prefix = "";
        if (nameBytes.length > 100) {
            int split = fullPath.lastIndexOf('/');
            while (split > 0) {
                String p = fullPath.substring(0, split);
                String n = fullPath.substring(split + 1);
                if (p.getBytes(StandardCharsets.UTF_8).length <= 155
                        && n.getBytes(StandardCharsets.UTF_8).length <= 100) {
                    prefix = p;
                    name = n;
                    break;
                }
                split = fullPath.lastIndexOf('/', split - 1);
            }
            if (prefix.isEmpty()) {
                throw new IOException("文件路径过长（超过 USTAR 限制）: " + fullPath);
            }
        }
        putAscii(hdr, 0, 100, name);
        putOctal(hdr, 100, 8, mode);
        putOctal(hdr, 108, 8, 0);
        putOctal(hdr, 116, 8, 0);
        putOctal(hdr, 124, 12, size);
        putOctal(hdr, 136, 12, System.currentTimeMillis() / 1000L);
        for (int i = 148; i < 156; i++) hdr[i] = ' ';
        hdr[156] = '0';
        putAscii(hdr, 257, 6, "ustar");
        hdr[263] = '0';
        hdr[264] = '0';
        if (!prefix.isEmpty()) {
            putAscii(hdr, 345, 155, prefix);
        }
        int sum = 0;
        for (byte b : hdr) sum += (b & 0xff);
        putOctal(hdr, 148, 7, sum);
        hdr[155] = ' ';
        out.write(hdr);
    }

    private static void putAscii(byte[] dst, int off, int len, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(b, 0, dst, off, Math.min(b.length, len));
    }

    private static void putOctal(byte[] dst, int off, int len, long value) {
        String s = Long.toOctalString(value);
        int start = off + len - 1 - s.length();
        for (int i = off; i < start; i++) dst[i] = '0';
        for (int i = 0; i < s.length(); i++) {
            int pos = start + i;
            if (pos >= off && pos < off + len - 1) dst[pos] = (byte) s.charAt(i);
        }
        dst[off + len - 1] = 0;
    }

    private static void copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[65536];
        int n;
        long left = max;
        while ((n = in.read(buf)) != -1) {
            left -= n;
            if (left < 0) throw new IOException("文件超出大小限制");
            out.write(buf, 0, n);
        }
    }

    private static byte[] readFileBytes(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            copy(in, out, 16 * 1024 * 1024);
            return out.toByteArray();
        }
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String formatMb(long bytes) {
        return String.format(Locale.ROOT, "%.1f MiB", bytes / (1024.0 * 1024.0));
    }

    private static void check(boolean b, String s) throws IOException {
        if (!b) throw new IOException(s);
    }
}
