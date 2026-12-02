package dev.local.omaplusperm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The module's settings, opened from Vector's module list or the app drawer. Every change is saved at once and SystemUI
 * is told to read them again, so they work with any home app, without Omalauncher+. Built in code: the module has no
 * resources (no aapt2 here).
 */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout list;
    private TextView status;
    private final List<View> previewOnly = new ArrayList<>();

    private static boolean ru() {
        return "ru".equals(Locale.getDefault().getLanguage()) || "uk".equals(Locale.getDefault().getLanguage());
    }

    private static String t(String en, String ru) {
        return ru() ? ru : en;
    }

    @Override
    protected void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_DeviceDefault_DayNight);
        super.onCreate(state);
        prefs = Prefs.of(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(list);
        setContentView(scroll);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showStatus();
    }

    private void build() {
        list.removeAllViews();
        previewOnly.clear();

        status = text("", 13, false);
        status.setPadding(0, dp(4), 0, dp(8));
        list.addView(status);

        header(t("Back gesture in every app", "Жест назад во всех приложениях"));
        toggle(Prefs.PREVIEW, Prefs.D_PREVIEW,
                t("Predictive back preview", "Предиктивный жест назад"),
                t("In apps that handle back themselves, the window shrinks under the finger as on a Pixel, with any home app.",
                  "В приложениях, которые сами обрабатывают «назад», окно уменьшается под пальцем, как на Pixel. Работает с любым лаунчером."),
                on -> enable(previewOnly, on));

        previewOnly.add(toggle(Prefs.FOLLOW, Prefs.D_FOLLOW,
                t("Follow Omalauncher+ while it's home", "Брать вид из Omalauncher+, когда он лаунчер"),
                t("While Omalauncher+ is the home app, the look, strength, corners and background come from its settings. With another launcher the settings below are used.",
                  "Пока Omalauncher+ — главный экран, вид, сила, углы и фон берутся из его настроек (и его выключатель тоже). С другим лаунчером — настройки ниже."),
                null));

        previewOnly.add(sub(t("Closing with other launchers", "Закрытие с другими лаунчерами")));
        RadioGroup closing = new RadioGroup(this);
        String cs = prefs.getString(Prefs.CLOSE_STYLE, Prefs.D_CLOSE_STYLE);
        cs = Prefs.closeStyle(cs);
        String[][] closeStyles = {
            {"ios", t("iOS — into the middle on a springy bounce, home settling from a little zoom (as in Omalauncher+)", "iOS — в центр с лёгким пружинящим отскоком, главный экран чуть «приезжает» из зума (как в Omalauncher+)")},
            {"pixel", t("Pixel / Nothing — down into a circle just above the dock, home rising up (Launcher3's own)", "Pixel / Nothing — вниз, в кружок над доком, главный экран поднимается навстречу (как в Launcher3)")},
            {"oneplus", t("OnePlus — quick and smooth, no bounce, into the middle (ColorOS / OxygenOS)", "OnePlus — быстро и плавно, без отскока, в центр (ColorOS / OxygenOS)")},
            {"fade", t("Simple — shrinks on and fades", "Простое — уменьшается дальше и растворяется")},
            {"android", t("Android's own (starts again from full size)", "Как в Android (начинается заново с полного размера)")},
        };
        for (String[] c : closeStyles) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(c[1]);
            rb.setChecked(c[0].equals(cs));
            rb.setOnCheckedChangeListener((v, checked) -> {
                if (checked) save(prefs.edit().putString(Prefs.CLOSE_STYLE, c[0]));
            });
            closing.addView(rb);
        }
        list.addView(closing);
        previewOnly.add(closing);

        previewOnly.add(sub(t("Where the window goes", "Куда уходит окно")));
        RadioGroup target = new RadioGroup(this);
        String ct = prefs.getString(Prefs.CLOSE_TARGET, Prefs.D_CLOSE_TARGET);
        String[][] targets = {
            {"style", t("As the style has it", "Как в выбранном стиле")},
            {"center", t("Into the middle", "В центр экрана")},
            {"bottom", t("Down, just above the dock", "Вниз, к доку")},
        };
        for (String[] c : targets) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(c[1]);
            rb.setChecked(c[0].equals(ct));
            rb.setOnCheckedChangeListener((v, checked) -> {
                if (checked) save(prefs.edit().putString(Prefs.CLOSE_TARGET, c[0]));
            });
            target.addView(rb);
        }
        list.addView(target);
        previewOnly.add(target);
        previewOnly.add(slider(t("Closing speed", "Скорость закрытия"), Prefs.CLOSE_SPEED, Prefs.D_CLOSE_SPEED, 0.5f, 2f, 0.1f, v -> String.format(Locale.ROOT, "×%.1f", v)));
        TextView closeNote = text(t("Played by the module itself, with any launcher; Omalauncher+ isn't needed.", "Рисует сам модуль, с любым лаунчером; Omalauncher+ не нужен."), 12, false);
        closeNote.setAlpha(0.7f);
        list.addView(closeNote);
        previewOnly.add(closeNote);

        previewOnly.add(sub(t("Look", "Вид")));
        String[][] styles = {
            {"card", t("Card", "Карточка"), t("shrinks, a little to the side", "уменьшается, чуть в сторону")},
            {"slide", t("Slide", "Сдвиг"), t("moves away from the edge", "уезжает от края")},
            {"subtle", t("Subtle", "Едва заметно"), t("barely moves", "почти не двигается")},
            {"follow", t("Follow the finger", "За пальцем"), t("goes where the finger goes", "идёт за пальцем")},
        };
        RadioGroup group = new RadioGroup(this);
        String current = prefs.getString(Prefs.STYLE, Prefs.D_STYLE);
        for (String[] s : styles) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(s[1] + " — " + s[2]);
            b.setChecked(s[0].equals(current));
            b.setOnCheckedChangeListener((v, checked) -> {
                if (checked) save(prefs.edit().putString(Prefs.STYLE, s[0]));
            });
            group.addView(b);
        }
        list.addView(group);
        previewOnly.add(group);

        previewOnly.add(slider(t("Strength", "Сила"), Prefs.STRENGTH, Prefs.D_STRENGTH, 0.3f, 2f, 0.1f, v -> String.format(Locale.ROOT, "×%.1f", v)));
        previewOnly.add(slider(t("Corner radius", "Скругление углов"), Prefs.CORNERS, Prefs.D_CORNERS, 0f, 48f, 1f, v -> Math.round(v) + " dp"));
        previewOnly.add(intSlider(t("Draw-in on release", "Дотягивание при отпускании"), Prefs.RELEASE, Prefs.D_RELEASE, 0, 200, 10, v -> v + "%"));

        previewOnly.add(sub(t("Behind the window", "Фон за окном")));
        RadioGroup backdrop = new RadioGroup(this);
        String bd = prefs.getString(Prefs.BACKDROP, Prefs.D_BACKDROP);
        String[][] backdrops = {
            {"wallpaper", t("Wallpaper", "Обои")},
            {"none", t("Black (as Android leaves it)", "Чёрный (как в Android)")},
        };
        for (String[] s : backdrops) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(s[1]);
            b.setChecked(s[0].equals(bd));
            b.setOnCheckedChangeListener((v, checked) -> {
                if (checked) save(prefs.edit().putString(Prefs.BACKDROP, s[0]));
            });
            backdrop.addView(b);
        }
        list.addView(backdrop);
        previewOnly.add(backdrop);
        previewOnly.add(toggle(Prefs.BLUR, Prefs.D_BLUR, t("Blur the wallpaper", "Размыть обои"), null, null));
        previewOnly.add(intSlider(t("Darken", "Затемнение"), Prefs.DIM, Prefs.D_DIM, 0, 80, 5, v -> v + "%"));

        previewOnly.add(sub(t("Apps", "Приложения")));
        Button excluded = new Button(this);
        excluded.setAllCaps(false);
        excluded.setText(excludedLabel());
        excluded.setOnClickListener(v -> pickExcluded(excluded));
        list.addView(excluded);
        previewOnly.add(excluded);

        header(t("Omalauncher widgets in other launchers", "Виджеты Omalauncher в других лаунчерах"));
        TextView widgetsNote = text(t("Add \"omalauncher widget\" from your launcher's widget list and pick one of your widgets: with the launcher in this module's scope it shows live, animations, terminal and taps included.",
                "Добавьте «виджет omalauncher» из списка виджетов вашего лаунчера и выберите свой виджет: если лаунчер в scope модуля, он показывается живым — с анимациями, терминалом и нажатиями."), 13, false);
        widgetsNote.setAlpha(0.7f);
        list.addView(widgetsNote);
        Button scope = new Button(this);
        scope.setAllCaps(false);
        scope.setText(t("Add all launchers to the module's scope", "Подключить все лаунчеры (добавить в scope)"));
        scope.setOnClickListener(v -> addLaunchers(scope));
        list.addView(scope);

        header("Omalauncher+");
        TextView note = text(t("Only while Omalauncher+ is the home app; with another launcher these do nothing.",
                "Только пока Omalauncher+ — главный экран; с другим лаунчером ни на что не влияют."), 13, false);
        list.addView(note);
        toggle(Prefs.BACK_TO_HOME, Prefs.D_BACK_TO_HOME,
                t("Back to home in Omalauncher+", "Возврат домой в Omalauncher+"),
                t("The back gesture to home plays Omalauncher+'s own animation, as with the phone's launcher.",
                  "Жест назад на главный экран играет анимацию Omalauncher+, как у родного лаунчера."), null);
        toggle(Prefs.CLOSE_TO_ICON, Prefs.D_CLOSE_TO_ICON,
                t("Apps close into their icon", "Приложения закрываются в иконку"),
                t("Apps closing to home play Omalauncher+'s closing animation.",
                  "Закрытие приложения на главный экран играет анимацию Omalauncher+."), null);
        TextView perm = text(t("In System Framework the module also lets Omalauncher+ (and only it) run its launch animations; that has no setting.",
                "В System Framework модуль также разрешает Omalauncher+ (и только ему) свои анимации запуска; это не настраивается."), 12, false);
        perm.setPadding(0, dp(8), 0, 0);
        list.addView(perm);

        Button reset = new Button(this);
        reset.setAllCaps(false);
        reset.setText(t("Reset to defaults", "Сбросить настройки"));
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(t("Reset every setting?", "Сбросить все настройки?"))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    long seen = prefs.getLong(Prefs.SEEN, 0);
                    save(prefs.edit().clear().putLong(Prefs.SEEN, seen));
                    build();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(24);
        list.addView(reset, lp);

        enable(previewOnly, prefs.getBoolean(Prefs.PREVIEW, Prefs.D_PREVIEW));
        showStatus();
    }

    private void showStatus() {
        if (status == null) return;
        long seen = prefs.getLong(Prefs.SEEN, 0);
        if (seen == 0) {
            status.setText(t("System UI hasn't read these settings yet: is the module on in Vector with System UI in its scope? Then restart System UI.",
                    "System UI ещё не читал эти настройки: модуль включён в Vector со scope System UI? Затем перезапусти System UI."));
        } else {
            status.setText(t("System UI read them ", "System UI прочитал настройки ")
                    + DateUtils.getRelativeTimeSpanString(seen, System.currentTimeMillis(), DateUtils.SECOND_IN_MILLIS)
                    + t(". Changes apply at once.", ". Изменения применяются сразу."));
        }
    }

    private interface OnToggle {
        void changed(boolean on);
    }

    private interface Format {
        String of(float v);
    }

    private interface IntFormat {
        String of(int v);
    }

    private View toggle(String key, boolean def, String title, String summary, OnToggle also) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, false));
        if (summary != null) {
            TextView s = text(summary, 13, false);
            s.setAlpha(0.7f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((CompoundButton v, boolean on) -> {
            save(prefs.edit().putBoolean(key, on));
            if (also != null) also.changed(on);
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        list.addView(row);
        return row;
    }

    private View slider(String title, String key, float def, float min, float max, float step, Format format) {
        int steps = Math.round((max - min) / step);
        float value = prefs.getFloat(key, def);
        return seek(title, steps, Math.round((value - min) / step), p -> format.of(min + p * step),
                p -> save(prefs.edit().putFloat(key, min + p * step)));
    }

    private View intSlider(String title, String key, int def, int min, int max, int step, IntFormat format) {
        int steps = (max - min) / step;
        int value = prefs.getInt(key, def);
        return seek(title, steps, (value - min) / step, p -> format.of(min + p * step), p -> save(prefs.edit().putInt(key, min + p * step)));
    }

    private interface Label {
        String of(int progress);
    }

    private interface Store {
        void at(int progress);
    }

    private View seek(String title, int steps, int progress, Label label, Store store) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, dp(4));
        TextView head = text(title + ": " + label.of(progress), 15, false);
        box.addView(head);
        SeekBar bar = new SeekBar(this);
        bar.setMax(steps);
        bar.setProgress(progress);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                head.setText(title + ": " + label.of(p));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                store.at(s.getProgress());
            }
        });
        box.addView(bar);
        list.addView(box);
        return box;
    }

    /**
     * Every home app but Omalauncher+ into the module's scope, with Vector's CLI as root, then restarted so the module
     * loads in it. Needs root for this app (KernelSU's superuser list); without it, says to add them in Vector.
     */
    private void addLaunchers(Button button) {
        List<String> launchers = new ArrayList<>();
        for (ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) {
            String pkg = r.activityInfo.packageName;
            // Settings' FallbackHome is a home activity too, only shown while the phone starts.
            if (!launchers.contains(pkg) && !"dev.omalauncher.plus".equals(pkg) && !"com.android.settings".equals(pkg)) launchers.add(pkg);
        }
        if (launchers.isEmpty()) return;
        button.setEnabled(false);
        StringBuilder cmd = new StringBuilder("/data/adb/modules/zygisk_vector/cli scope add " + Prefs.PKG);
        for (String l : launchers) cmd.append(' ').append(l).append("/0");
        for (String l : launchers) cmd.append(" && am force-stop ").append(l);
        new Thread(() -> {
            int code;
            try {
                Process proc = new ProcessBuilder("su", "-c", cmd.toString()).redirectErrorStream(true).start();
                proc.getInputStream().readAllBytes();
                code = proc.waitFor();
            } catch (Exception e) {
                code = -1;
            }
            final boolean ok = code == 0;
            runOnUiThread(() -> {
                button.setEnabled(true);
                new AlertDialog.Builder(this)
                        .setMessage(ok
                                ? t("Added and restarted: ", "Добавлены и перезапущены: ") + String.join(", ", launchers)
                                : t("Root wasn't given to this app. Allow it in KernelSU, or add the launchers to the module's scope in Vector yourself.",
                                    "Приложению модуля не дали root. Разрешите его в KernelSU или добавьте лаунчеры в scope модуля в Vector вручную."))
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        }, "OmaPlusScope").start();
    }

    private String excludedLabel() {
        int n = prefs.getStringSet(Prefs.EXCLUDED, Collections.emptySet()).size();
        return t("Apps without the preview: ", "Приложения без анимации: ") + n;
    }

    private void pickExcluded(Button button) {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        List<String[]> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : found) {
            ApplicationInfo ai = r.activityInfo.applicationInfo;
            if (!seen.add(ai.packageName)) continue;
            apps.add(new String[] {ai.packageName, String.valueOf(ai.loadLabel(pm))});
        }
        Set<String> chosen = new HashSet<>(prefs.getStringSet(Prefs.EXCLUDED, Collections.emptySet()));
        apps.sort((a, b) -> {
            boolean ia = chosen.contains(a[0]), ib = chosen.contains(b[0]);
            if (ia != ib) return ia ? -1 : 1;
            return a[1].compareToIgnoreCase(b[1]);
        });
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i)[1];
            checked[i] = chosen.contains(apps.get(i)[0]);
        }
        new AlertDialog.Builder(this)
                .setTitle(t("No preview in", "Без анимации в"))
                .setMultiChoiceItems(labels, checked, (d, which, on) -> {
                    if (on) chosen.add(apps.get(which)[0]);
                    else chosen.remove(apps.get(which)[0]);
                })
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    save(prefs.edit().putStringSet(Prefs.EXCLUDED, chosen));
                    button.setText(excludedLabel());
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Saved, and SystemUI told to read the settings again. */
    private void save(SharedPreferences.Editor e) {
        e.commit();
        sendBroadcast(new Intent(Prefs.CHANGED).setPackage(Prefs.SYSTEM_UI));
        list.postDelayed(this::showStatus, 600);
    }

    private void enable(List<View> views, boolean on) {
        for (View v : views) {
            v.setAlpha(on ? 1f : 0.45f);
            setEnabledDeep(v, on);
        }
    }

    private static void setEnabledDeep(View v, boolean on) {
        v.setEnabled(on);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) setEnabledDeep(g.getChildAt(i), on);
        }
    }

    private void header(String s) {
        TextView h = text(s, 14, true);
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)) h.setTextColor(tv.data);
        h.setPadding(0, dp(20), 0, dp(4));
        list.addView(h);
    }

    private View sub(String s) {
        TextView h = text(s, 14, true);
        h.setPadding(0, dp(14), 0, dp(2));
        list.addView(h);
        return h;
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
