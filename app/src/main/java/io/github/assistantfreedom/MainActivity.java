package io.github.assistantfreedom;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Main settings surface for the module. */
public final class MainActivity extends Activity {
    private static final int REQUEST_PICK_LAUNCHER = 1001;
    private static final int REQUEST_ROLE_ASSISTANT = 1002;
    private static final long EXPAND_DURATION_MS = 240L;

    private static final int COLOR_BACKGROUND = Color.rgb(8, 9, 10);
    private static final int COLOR_SURFACE = Color.rgb(19, 21, 23);
    private static final int COLOR_SURFACE_PRESSED = Color.rgb(31, 33, 36);
    private static final int COLOR_STROKE = Color.rgb(46, 49, 53);
    private static final int COLOR_DIVIDER = Color.rgb(39, 42, 45);
    private static final int COLOR_PRIMARY = Color.rgb(245, 245, 247);
    private static final int COLOR_SECONDARY = Color.rgb(175, 178, 184);
    private static final int COLOR_MUTED = Color.rgb(128, 132, 139);
    private static final int COLOR_ACCENT = Color.rgb(255, 174, 74);

    private static final AssistantSpec[] KNOWN_ASSISTANTS = {
            new AssistantSpec("com.miui.voiceassist", "超级小爱", true),
            new AssistantSpec("com.openai.chatgpt", "ChatGPT", false),
            new AssistantSpec("com.google.android.apps.bard", "Gemini", false),
            new AssistantSpec("com.anthropic.claude", "Claude", false)
    };
    private static final Set<String> HIDDEN_ASSISTANT_PACKAGES = Set.of(
            "com.google.android.googlequicksearchbox");

    private ScrollView scroll;
    private LinearLayout screen;
    private TextView statusText;
    private View statusDot;
    private TextView detectionCount;
    private LinearLayout detectionBody;
    private TextView blockTitle;
    private TextView blockState;
    private Button blockAction;
    private TextView targetSummary;
    private LinearLayout targetBody;
    private TextView wakeSummary;
    private LinearLayout wakeBody;
    private final XiaoAiRootManager xiaoAiManager = new XiaoAiRootManager();
    private boolean xiaoAiBlocked;
    private boolean xiaoAiStateKnown;
    private boolean xiaoAiBusy;
    private int restartReasons;
    private boolean firstResume = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        migrateLegacyGoogleTarget();
        restartReasons = ConfigStore.restartReasons(this);
        configureWindow();
        buildScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (firstResume) {
            firstResume = false;
            return;
        }
        refreshDynamicContent();
        refreshXiaoAiRootStatus();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(COLOR_BACKGROUND);
        window.setNavigationBarColor(COLOR_BACKGROUND);
        window.setNavigationBarDividerColor(COLOR_BACKGROUND);
        window.getDecorView().setSystemUiVisibility(0);
    }

    private void buildScreen() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(COLOR_BACKGROUND);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER_HORIZONTAL);
        screen.setPadding(dp(18), dp(30), dp(18), dp(36));
        scroll.addView(screen, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text("Assistant Freedom", 32, COLOR_PRIMARY, Typeface.BOLD);
        title.setLetterSpacing(-0.025f);
        screen.addView(title, linearMatchWrap(dp(10), dp(22)));

        screen.addView(createStatusPill(), linearMatchWrap(0, dp(16)));

        ExpandableCard detectionCard = new ExpandableCard(
                android.R.drawable.ic_btn_speak_now,
                "检测本机可用语音助手",
                "正在检测",
                true);
        detectionCount = detectionCard.summary;
        detectionBody = detectionCard.body;
        addCard(detectionCard);

        ExpandableCard blockCard = new ExpandableCard(
                android.R.drawable.ic_lock_lock,
                "一键屏蔽超级小爱",
                "未屏蔽",
                false);
        blockTitle = blockCard.title;
        blockState = blockCard.summary;
        blockCard.body.addView(bodyDivider());
        TextView blockDescription = bodyText(
                "停用超级小爱的主应用、代理与浮层，保留应用数据，也不会停用小爱语音引擎。恢复时会重新启用这三个组件。",
                COLOR_SECONDARY);
        blockCard.body.addView(blockDescription, bodyRowParams(dp(14), dp(12)));
        blockAction = neutralButton("");
        blockAction.setOnClickListener(v -> requestXiaoAiBlocked(!xiaoAiBlocked));
        blockCard.body.addView(blockAction, bodyButtonParams(dp(2), dp(16)));
        addCard(blockCard);

        ExpandableCard targetCard = new ExpandableCard(
                android.R.drawable.ic_menu_compass,
                "设置指定唤起语音助手",
                "未指定",
                true);
        targetSummary = targetCard.summary;
        targetBody = targetCard.body;
        addCard(targetCard);

        ExpandableCard wakeCard = new ExpandableCard(
                android.R.drawable.ic_menu_manage,
                "唤起方式",
                "未接管物理按键",
                false);
        wakeSummary = wakeCard.summary;
        wakeBody = wakeCard.body;
        addCard(wakeCard);

        setContentView(scroll);
        refreshDynamicContent();
        refreshXiaoAiRootStatus();
    }

    private View createStatusPill() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(18), dp(10), dp(18), dp(10));
        pill.setBackground(rounded(COLOR_SURFACE, COLOR_STROKE, 18));

        statusDot = new View(this);
        pill.addView(statusDot, new LinearLayout.LayoutParams(dp(12), dp(12)));

        statusText = text("", 16, COLOR_PRIMARY, Typeface.NORMAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = dp(14);
        pill.addView(statusText, textParams);
        return pill;
    }

    private void addCard(ExpandableCard card) {
        screen.addView(card.container, linearMatchWrap(0, dp(12)));
    }

    private void refreshDynamicContent() {
        int oldScroll = scroll == null ? 0 : scroll.getScrollY();
        List<AssistantTarget> detected = discoverAssistants();
        rebuildDetectionList(detected);
        rebuildTargetList(detected);
        rebuildWakeOptions();
        refreshBlockState();
        refreshStatus();
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, oldScroll));
    }

    private List<AssistantTarget> discoverAssistants() {
        PackageManager pm = getPackageManager();
        Map<String, AssistantTarget> result = new LinkedHashMap<>();

        for (AssistantSpec spec : KNOWN_ASSISTANTS) {
            AssistantTarget target = targetForPackage(pm, spec);
            if (target != null) result.put(spec.packageName, target);
        }

        Intent assistIntent = new Intent(Intent.ACTION_ASSIST);
        List<ResolveInfo> handlers = pm.queryIntentActivities(assistIntent, PackageManager.MATCH_ALL);
        for (ResolveInfo info : handlers) {
            if (info.activityInfo == null) continue;
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(getPackageName())
                    || HIDDEN_ASSISTANT_PACKAGES.contains(packageName)
                    || result.containsKey(packageName)) continue;
            ComponentName component = new ComponentName(packageName, info.activityInfo.name);
            Drawable icon = info.loadIcon(pm);
            String label = safeLabel(info.loadLabel(pm), packageName);
            result.put(packageName, new AssistantTarget(packageName, component, label, icon, false));
        }
        return new ArrayList<>(result.values());
    }

    private AssistantTarget targetForPackage(PackageManager pm, AssistantSpec spec) {
        try {
            ApplicationInfo application = pm.getApplicationInfo(
                    spec.packageName, PackageManager.MATCH_DISABLED_COMPONENTS);
            Intent launch = pm.getLaunchIntentForPackage(spec.packageName);
            ComponentName component = launch == null ? null : launch.getComponent();
            String installedLabel = safeLabel(application.loadLabel(pm), spec.fallbackLabel);
            String label = spec.fallbackLabel.isEmpty() ? installedLabel : spec.fallbackLabel;
            return new AssistantTarget(
                    spec.packageName,
                    component,
                    label,
                    application.loadIcon(pm),
                    spec.systemAssistant);
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    private void rebuildDetectionList(List<AssistantTarget> detected) {
        detectionBody.removeAllViews();
        detectionBody.addView(bodyDivider());
        detectionCount.setText("已检测 " + detected.size() + " 个");
        if (detected.isEmpty()) {
            TextView empty = bodyText("未检测到可用语音助手", COLOR_MUTED);
            detectionBody.addView(empty, bodyRowParams(dp(18), dp(18)));
            return;
        }
        LinearLayout gridRow = null;
        for (int index = 0; index < detected.size(); index++) {
            if (index % 2 == 0) {
                gridRow = new LinearLayout(this);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                gridRow.setPadding(dp(4), dp(2), dp(4), dp(2));
                detectionBody.addView(gridRow, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            gridRow.addView(assistantDisplayRow(detected.get(index), true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (index == detected.size() - 1 && detected.size() % 2 == 1) {
                gridRow.addView(new View(this),
                        new LinearLayout.LayoutParams(0, 0, 1f));
            }
        }
    }

    private void rebuildTargetList(List<AssistantTarget> detected) {
        targetBody.removeAllViews();
        targetBody.addView(bodyDivider());
        ComponentName selected = readConfig().component();
        AssistantTarget selectedTarget = null;
        int selectableCount = 0;
        for (AssistantTarget target : detected) {
            if (target.component == null || target.systemAssistant
                    || !RoutePolicy.isAllowedComponent(target.component)) continue;
            if (selectableCount > 0) targetBody.addView(insetDivider());
            targetBody.addView(assistantSelectionRow(target, selected));
            selectableCount++;
            if (selected != null && selected.equals(target.component)) selectedTarget = target;
        }

        if (selectedTarget != null) {
            targetSummary.setText(selectedTarget.label);
        } else if (selected != null) {
            targetSummary.setText(appLabel(selected));
        } else {
            targetSummary.setText("未指定");
        }

        if (selectableCount == 0) {
            TextView empty = bodyText("没有可直接唤起的已安装助手", COLOR_MUTED);
            targetBody.addView(empty, bodyRowParams(dp(18), dp(14)));
        }

    }

    private void rebuildWakeOptions() {
        wakeBody.removeAllViews();
        wakeBody.addView(bodyDivider());
        boolean intercept = readConfig().interceptEnabled;

        wakeBody.addView(wakeOption(
                "不接管物理按键",
                "仅使用系统默认 Assistant 设置，不拦截系统快捷键",
                !intercept,
                false));
        wakeBody.addView(insetDivider());
        wakeBody.addView(wakeOption(
                "长按电源键 · 0.5 秒",
                "HyperOS 推荐",
                intercept,
                true));
        Button requestRole = secondaryButton("打开系统助手设置");
        requestRole.setOnClickListener(v -> openSystemAssistantSettings());
        wakeBody.addView(requestRole, bodyButtonParams(dp(8), dp(16)));
        wakeSummary.setText(intercept ? "长按电源键 · 0.5 秒" : "未接管物理按键");
    }

    private View wakeOption(String title, String subtitle, boolean checked, boolean enableIntercept) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(14), dp(14), dp(14));
        row.setBackground(selectableBackground());
        row.setOnClickListener(v -> {
            if (readConfig().interceptEnabled == enableIntercept) return;
            ConfigStore.prefs(this).edit()
                    .putBoolean(ConfigStore.KEY_INTERCEPT_ENABLED, enableIntercept)
                    .apply();
            markRestartRequired(ConfigStore.RESTART_REASON_WAKE_METHOD);
            refreshDynamicContent();
            Toast.makeText(this,
                    enableIntercept
                            ? "已改为长按电源键 · 重启后生效"
                            : "已改为不接管物理按键 · 重启后生效",
                    Toast.LENGTH_SHORT).show();
        });

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(title, 16, COLOR_PRIMARY, Typeface.NORMAL);
        TextView detail = text(subtitle, 12, COLOR_MUTED, Typeface.NORMAL);
        detail.setPadding(0, dp(4), 0, 0);
        labels.addView(name);
        labels.addView(detail);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        RadioButton radio = new RadioButton(this);
        radio.setClickable(false);
        radio.setFocusable(false);
        radio.setChecked(checked);
        radio.setButtonTintList(radioTint());
        row.addView(radio, new LinearLayout.LayoutParams(dp(44), dp(44)));
        return row;
    }

    private View assistantDisplayRow(AssistantTarget target, boolean compact) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(compact ? 12 : 18), dp(compact ? 9 : 10),
                dp(compact ? 8 : 18), dp(compact ? 9 : 10));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(target.icon);
        int iconSize = compact ? 38 : 42;
        row.addView(icon, new LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)));

        TextView label = text(target.label, compact ? 15 : 17, COLOR_PRIMARY, Typeface.NORMAL);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = dp(compact ? 12 : 16);
        row.addView(label, labelParams);
        return row;
    }

    private View assistantSelectionRow(AssistantTarget target, ComponentName selected) {
        LinearLayout row = (LinearLayout) assistantDisplayRow(target, true);
        row.setPadding(dp(18), dp(5), dp(12), dp(5));
        row.setBackground(selectableBackground());

        RadioButton radio = new RadioButton(this);
        radio.setClickable(false);
        radio.setFocusable(false);
        radio.setButtonTintList(radioTint());
        radio.setChecked(target.component.equals(selected));
        row.addView(radio, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.setOnClickListener(v -> {
            ConfigStore.saveTarget(this, target.component);
            refreshDynamicContent();
            Toast.makeText(this, "已选择 " + target.label, Toast.LENGTH_SHORT).show();
        });
        return row;
    }

    private void refreshBlockState() {
        blockTitle.setText(xiaoAiBlocked ? "一键还原超级小爱" : "一键屏蔽超级小爱");
        blockState.setText(xiaoAiBusy ? "处理中" : xiaoAiStateKnown
                ? (xiaoAiBlocked ? "已屏蔽" : "未屏蔽")
                : "检测中");
        blockAction.setText(xiaoAiBusy ? "正在处理…"
                : (xiaoAiBlocked ? "还原超级小爱" : "屏蔽超级小爱"));
        blockAction.setEnabled(!xiaoAiBusy);
        blockAction.setAlpha(xiaoAiBusy ? 0.55f : 1f);
    }

    private void requestXiaoAiBlocked(boolean blocked) {
        if (xiaoAiBusy) return;
        xiaoAiBusy = true;
        refreshBlockState();
        CompletableFuture<XiaoAiRootManager.OperationResult> operation = blocked
                ? xiaoAiManager.disableAsync()
                : xiaoAiManager.restoreAsync();
        operation.whenComplete((result, error) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            xiaoAiBusy = false;
            if (error != null || result == null) {
                refreshBlockState();
                Toast.makeText(this, "Root 操作失败，请检查授权", Toast.LENGTH_LONG).show();
                return;
            }
            applyXiaoAiResult(result);
            if (result.success && hasInstalledXiaoAi(result)) {
                ConfigStore.prefs(this).edit()
                        .putBoolean(ConfigStore.KEY_BLOCK_XIAOAI_POWER, blocked)
                        .apply();
                markRestartRequired(ConfigStore.RESTART_REASON_XIAOAI);
                Toast.makeText(this,
                        blocked ? "已屏蔽超级小爱，重启后生效" : "已还原超级小爱，重启后生效",
                        Toast.LENGTH_SHORT).show();
            } else {
                String message = result.rootAvailable
                        ? "未能完成操作：" + summarizeXiaoAiResult(result)
                        : "未获得 Root 权限，请在授权后重试";
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            }
        }));
    }

    private void refreshXiaoAiRootStatus() {
        if (xiaoAiBusy) return;
        xiaoAiBusy = true;
        refreshBlockState();
        xiaoAiManager.readStatusAsync().whenComplete((result, error) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            xiaoAiBusy = false;
            if (error == null && result != null) applyXiaoAiResult(result);
            else {
                xiaoAiStateKnown = false;
                blockState.setText("状态未知");
                refreshBlockState();
            }
        }));
    }

    private void applyXiaoAiResult(XiaoAiRootManager.OperationResult result) {
        boolean hasInstalled = false;
        boolean allInstalledDisabled = true;
        boolean anyUnknown = false;
        boolean anyEnabled = false;
        for (XiaoAiRootManager.PackageState state : result.states().values()) {
            if (state == XiaoAiRootManager.PackageState.NOT_INSTALLED) continue;
            hasInstalled = true;
            if (state == XiaoAiRootManager.PackageState.UNKNOWN) anyUnknown = true;
            if (state == XiaoAiRootManager.PackageState.ENABLED) anyEnabled = true;
            if (state != XiaoAiRootManager.PackageState.DISABLED) allInstalledDisabled = false;
        }
        xiaoAiStateKnown = result.rootAvailable && hasInstalled && !anyUnknown;
        xiaoAiBlocked = xiaoAiStateKnown && allInstalledDisabled;
        refreshBlockState();
        if (!result.rootAvailable) blockState.setText("需要 Root");
        else if (!hasInstalled) blockState.setText("未安装");
        else if (anyUnknown) blockState.setText("状态未知");
        else if (anyEnabled && !allInstalledDisabled
                && containsState(result, XiaoAiRootManager.PackageState.DISABLED)) {
            blockState.setText("部分屏蔽");
        }
    }

    private boolean containsState(XiaoAiRootManager.OperationResult result,
            XiaoAiRootManager.PackageState expected) {
        for (XiaoAiRootManager.PackageState state : result.states().values()) {
            if (state == expected) return true;
        }
        return false;
    }

    private boolean hasInstalledXiaoAi(XiaoAiRootManager.OperationResult result) {
        for (XiaoAiRootManager.PackageState state : result.states().values()) {
            if (state != XiaoAiRootManager.PackageState.NOT_INSTALLED
                    && state != XiaoAiRootManager.PackageState.UNKNOWN) return true;
        }
        return false;
    }

    private String summarizeXiaoAiResult(XiaoAiRootManager.OperationResult result) {
        if (!hasInstalledXiaoAi(result)) return "未检测到超级小爱组件";
        for (XiaoAiRootManager.PackageResult packageResult : result.packageResults) {
            if (!packageResult.success) return packageResult.detail;
        }
        return result.detail;
    }

    private void markRestartRequired(int reason) {
        restartReasons |= reason;
        ConfigStore.markRestartRequired(this, reason);
        refreshStatus();
    }

    private void refreshStatus() {
        boolean restartRequired = restartReasons != 0;
        statusDot.setBackground(circle(restartRequired ? COLOR_ACCENT : COLOR_MUTED));
        if (restartRequired) {
            boolean wakeMethodChanged = (restartReasons
                    & ConfigStore.RESTART_REASON_WAKE_METHOD) != 0;
            boolean xiaoAiChanged = (restartReasons
                    & ConfigStore.RESTART_REASON_XIAOAI) != 0;
            if (wakeMethodChanged && xiaoAiChanged) {
                statusText.setText("待重启 · 多项设置将在重启后生效");
            } else if (wakeMethodChanged) {
                statusText.setText("待重启 · 唤起方式将在重启后生效");
            } else if (xiaoAiChanged) {
                statusText.setText("待重启 · 超级小爱状态将在重启后生效");
            } else {
                statusText.setText("待重启 · 设置将在重启后生效");
            }
            return;
        }
        ComponentName component = readConfig().component();
        statusText.setText("当前唤起 · " + (component == null ? "未指定" : appLabel(component)));
    }

    private void openSystemAssistantSettings() {
        Intent settingsIntent = new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS);
        if (settingsIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(settingsIntent);
            return;
        }
        requestAssistantRole();
    }

    /** Fallback for ROMs that do not expose the standard assistant settings page. */
    private void requestAssistantRole() {
        RoleManager roles = getSystemService(RoleManager.class);
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            startActivityForResult(
                    roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),
                    REQUEST_ROLE_ASSISTANT);
        } else {
            Toast.makeText(this, "此系统没有可请求的 Assistant 角色", Toast.LENGTH_LONG).show();
        }
    }

    private void pickLauncher() {
        Intent target = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Intent picker = new Intent(Intent.ACTION_PICK_ACTIVITY).putExtra(Intent.EXTRA_INTENT, target);
        startActivityForResult(picker, REQUEST_PICK_LAUNCHER);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ROLE_ASSISTANT) {
            refreshDynamicContent();
            return;
        }
        if (requestCode != REQUEST_PICK_LAUNCHER || resultCode != RESULT_OK || data == null) return;
        ComponentName component = data.getComponent();
        if (component == null) component = data.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME);
        if (RoutePolicy.isAllowedComponent(component)) {
            ConfigStore.saveTarget(this, component);
            refreshDynamicContent();
        } else {
            Toast.makeText(this, "不能选择本应用或超级小爱", Toast.LENGTH_LONG).show();
        }
    }

    private ConfigStore.Config readConfig() {
        return ConfigStore.read(this);
    }

    /** Maps the removed standalone Google choice to the Gemini choice on upgrade. */
    private void migrateLegacyGoogleTarget() {
        ComponentName selected = ConfigStore.read(this).component();
        if (selected == null
                || !"com.google.android.googlequicksearchbox".equals(selected.getPackageName())) {
            return;
        }
        Intent gemini = getPackageManager().getLaunchIntentForPackage(
                "com.google.android.apps.bard");
        if (gemini != null && gemini.getComponent() != null) {
            ConfigStore.saveTarget(this, gemini.getComponent());
        } else {
            ConfigStore.clearTarget(this);
        }
    }

    private String appLabel(ComponentName component) {
        try {
            return getPackageManager().getActivityInfo(
                            component, PackageManager.MATCH_DISABLED_COMPONENTS)
                    .loadLabel(getPackageManager()).toString();
        } catch (PackageManager.NameNotFoundException ignored) {
            try {
                return getPackageManager().getApplicationInfo(
                                component.getPackageName(), PackageManager.MATCH_DISABLED_COMPONENTS)
                        .loadLabel(getPackageManager()).toString();
            } catch (PackageManager.NameNotFoundException ignoredAgain) {
                return component.getPackageName();
            }
        }
    }

    private static String safeLabel(CharSequence label, String fallback) {
        if (label == null || label.length() == 0) return fallback;
        return label.toString();
    }

    private TextView text(String value, int sp, int color, int style) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTypeface(Typeface.create("sans-serif", style));
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView bodyText(String value, int color) {
        TextView view = text(value, 14, color, Typeface.NORMAL);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private Button neutralButton(String value) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(15);
        button.setTextColor(COLOR_BACKGROUND);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(rounded(COLOR_PRIMARY, COLOR_PRIMARY, 13));
        button.setMinHeight(dp(48));
        button.setPadding(dp(16), 0, dp(16), 0);
        return button;
    }

    private Button secondaryButton(String value) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(14);
        button.setTextColor(COLOR_PRIMARY);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(rounded(COLOR_SURFACE_PRESSED, COLOR_STROKE, 13));
        button.setMinHeight(dp(48));
        button.setPadding(dp(16), 0, dp(16), 0);
        return button;
    }

    private View bodyDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(COLOR_DIVIDER);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return divider;
    }

    private View insetDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        params.leftMargin = dp(78);
        params.rightMargin = dp(18);
        divider.setLayoutParams(params);
        return divider;
    }

    private LinearLayout.LayoutParams linearMatchWrap(int top, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = top;
        params.bottomMargin = bottom;
        return params;
    }

    private LinearLayout.LayoutParams bodyRowParams(int top, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(18);
        params.rightMargin = dp(18);
        params.topMargin = top;
        params.bottomMargin = bottom;
        return params;
    }

    private LinearLayout.LayoutParams bodyButtonParams(int top, int bottom) {
        return bodyRowParams(top, bottom);
    }

    private Drawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private Drawable circle(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    private Drawable selectableBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return getDrawable(value.resourceId);
    }

    private ColorStateList radioTint() {
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_checked},
                        new int[]{}
                },
                new int[]{COLOR_PRIMARY, COLOR_MUTED});
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class ExpandableCard {
        final LinearLayout container;
        final TextView title;
        final TextView summary;
        final LinearLayout body;
        final ImageView arrow;
        boolean expanded;

        ExpandableCard(int iconResource, String titleText, String summaryText, boolean initiallyExpanded) {
            container = new LinearLayout(MainActivity.this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setBackground(rounded(COLOR_SURFACE, COLOR_STROKE, 18));
            container.setClipToOutline(true);

            LinearLayout header = new LinearLayout(MainActivity.this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setMinimumHeight(dp(64));
            header.setPadding(dp(12), dp(8), dp(8), dp(8));
            header.setBackground(selectableBackground());

            FrameLayout iconCircle = new FrameLayout(MainActivity.this);
            iconCircle.setBackground(circle(COLOR_SURFACE_PRESSED));
            ImageView icon = new ImageView(MainActivity.this);
            icon.setImageResource(iconResource);
            icon.setColorFilter(COLOR_PRIMARY);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int iconPadding = dp(12);
            icon.setPadding(iconPadding, iconPadding, iconPadding, iconPadding);
            iconCircle.addView(icon, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            header.addView(iconCircle, new LinearLayout.LayoutParams(dp(42), dp(42)));

            title = text(titleText, 16, COLOR_PRIMARY, Typeface.NORMAL);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setAutoSizeTextTypeUniformWithConfiguration(
                    14, 16, 1, TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            titleParams.leftMargin = dp(11);
            titleParams.rightMargin = dp(5);
            header.addView(title, titleParams);

            summary = text(summaryText, 13, COLOR_SECONDARY, Typeface.NORMAL);
            summary.setSingleLine(true);
            summary.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            header.addView(summary, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            arrow = new ImageView(MainActivity.this);
            arrow.setImageResource(android.R.drawable.arrow_down_float);
            arrow.setColorFilter(COLOR_SECONDARY);
            arrow.setPadding(dp(7), dp(7), dp(7), dp(7));
            LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(dp(34), dp(34));
            header.addView(arrow, arrowParams);

            body = new LinearLayout(MainActivity.this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
            container.addView(header, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            container.addView(body, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            expanded = initiallyExpanded;
            arrow.setRotation(initiallyExpanded ? 180f : 0f);
            header.setOnClickListener(v -> setExpanded(!expanded, true));
        }

        void setExpanded(boolean shouldExpand, boolean animate) {
            if (expanded == shouldExpand) return;
            expanded = shouldExpand;
            arrow.animate()
                    .rotation(shouldExpand ? 180f : 0f)
                    .setDuration(animate ? EXPAND_DURATION_MS : 0L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            if (!animate) {
                body.setVisibility(shouldExpand ? View.VISIBLE : View.GONE);
                body.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                body.requestLayout();
                return;
            }

            body.clearAnimation();
            if (shouldExpand) body.setVisibility(View.VISIBLE);
            int width = Math.max(dp(280), container.getWidth());
            body.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int targetHeight = body.getMeasuredHeight();
            int startHeight = shouldExpand ? 0 : body.getHeight();
            int endHeight = shouldExpand ? targetHeight : 0;
            body.setAlpha(shouldExpand ? 0f : 1f);

            ValueAnimator animator = ValueAnimator.ofInt(startHeight, endHeight);
            animator.setDuration(EXPAND_DURATION_MS);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(value -> {
                body.getLayoutParams().height = (int) value.getAnimatedValue();
                body.setAlpha(shouldExpand ? value.getAnimatedFraction() : 1f - value.getAnimatedFraction());
                body.requestLayout();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (shouldExpand) {
                        body.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        body.setAlpha(1f);
                    } else {
                        body.setVisibility(View.GONE);
                    }
                    body.requestLayout();
                }
            });
            animator.start();
        }
    }

    private static final class AssistantSpec {
        final String packageName;
        final String fallbackLabel;
        final boolean systemAssistant;

        AssistantSpec(String packageName, String fallbackLabel, boolean systemAssistant) {
            this.packageName = packageName;
            this.fallbackLabel = fallbackLabel;
            this.systemAssistant = systemAssistant;
        }
    }

    private static final class AssistantTarget {
        final String packageName;
        final ComponentName component;
        final String label;
        final Drawable icon;
        final boolean systemAssistant;

        AssistantTarget(String packageName, ComponentName component, String label,
                Drawable icon, boolean systemAssistant) {
            this.packageName = packageName;
            this.component = component;
            this.label = label;
            this.icon = icon;
            this.systemAssistant = systemAssistant;
        }
    }
}
