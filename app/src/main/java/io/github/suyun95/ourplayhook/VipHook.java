/**
 * OurPlay 会员解锁。
 *
 * 目标类 com.excelliance.kxqp.gs.util.a4（SPAESUtil），方法按「名字 + 返回类型」定位，
 * 不看参数列表，所以版本间增删参数不用改这里。
 */

package io.github.suyun95.ourplayhook;

import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedInterface.ExceptionMode;
import io.github.libxposed.api.XposedModule;

final class VipHook {

    private static final String TAG = "OurPlayHook";

    /** 会员总类 */
    private static final String CLS = "com.excelliance.kxqp.gs.util.a4";

    /** 会员到期时间 2038-01-19 03:14:07 UTC，32 位 int 时间戳上限 */
    private static final String END_INT_MAX = "2147483647";

    /** 会员生效时间 2020-01-01 00:00:00 UTC */
    private static final String START_2020 = "1577836800";

    /** 返回 true 的判定方法 */
    private static final String[] BOOL = {
            "b", "c",
            "V", "W", "X", "Y", "Z",
            "a", "a0", "b0", "c0", "e0", "f0", "g0", "h0",
            "k", "l", "x",
    };

    /** 返回固定值的方法：等级 / 去广告 / 全平台 / 移动 Pro / 到期 ×4 / 起始 */
    private static final String[] CONST_NAME = {
            "T", "g", "h", "A", "s", "e", "j", "D", "N",
    };

    private static final Object[] CONST_VALUE = {
            100, 1, 1, 1, END_INT_MAX, END_INT_MAX, END_INT_MAX, END_INT_MAX, START_2020,
    };

    private VipHook() {
    }

    static void install(XposedModule module, ClassLoader cl, String pkg, String expectedVersion) {
        hookVersionGuard(module, pkg, expectedVersion);

        Class<?> target = load(CLS, cl);
        if (target == null) {
            module.log(Log.WARN, TAG, CLS + " 不存在，当前版本未适配");
            return;
        }

        int boolHit = hookBooleans(module, target);
        int constHit = hookConstants(module, target);
        boolean clock = hookClock(module, target);

        module.log(Log.INFO, TAG, CLS + " 命中 " + boolHit + " 个布尔 / "
                + constHit + " 个常量 / 时钟=" + (clock ? "ok" : "miss"));
        if (boolHit == 0 && constHit == 0) {
            module.log(Log.WARN, TAG, "全部未命中，混淆名可能变了");
        }
    }

    /** 宿主版本不符时弹 Toast（callApplicationOnCreate 每进程一次，此时 Application 已就绪） */
    private static void hookVersionGuard(XposedModule module, String pkg, String expectedVersion) {
        try {
            Method onCreate = Instrumentation.class.getDeclaredMethod("callApplicationOnCreate", Application.class);
            module.hook(onCreate)
                    .setExceptionMode(ExceptionMode.PROTECTIVE)
                    .setId("version-guard")
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        try {
                            Application app = (Application) chain.getArg(0);
                            if (app != null) {
                                checkAndToast(module, app, pkg, expectedVersion);
                            }
                        } catch (Throwable t) {
                            module.log(Log.WARN, TAG, "版本检查失败：" + t);
                        }
                        return result;
                    });
            module.log(Log.INFO, TAG, "版本护栏已挂载，预期 " + pkg + " = " + expectedVersion);
        } catch (Throwable t) {
            module.log(Log.WARN, TAG, "版本护栏挂载失败：" + t);
        }
    }

    /** 比对宿主 versionName，不一致就提示 */
    private static void checkAndToast(XposedModule module, Application app, String pkg, String expectedVersion) {
        String actual;
        try {
            PackageInfo info = app.getPackageManager().getPackageInfo(pkg, 0);
            actual = info == null ? null : info.versionName;
        } catch (Throwable t) {
            module.log(Log.WARN, TAG, "读取 versionName 失败：" + t);
            return;
        }
        if (actual == null || actual.isEmpty()) {
            return;
        }
        if (matches(actual, expectedVersion)) {
            module.log(Log.INFO, TAG, "版本 " + actual + " 与预期一致");
            return;
        }
        String msg = "OurPlayHook: only hook " + expectedVersion + "，当前 " + actual;
        module.log(Log.WARN, TAG, msg);
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> {
                    try {
                        Toast.makeText(app, msg, Toast.LENGTH_LONG).show();
                    } catch (Throwable ignored) {
                    }
                }, 1500L);
    }

    /** 兼容 8.7.9 与 8.7.9.11130 这种带后缀的版本号 */
    private static boolean matches(String actual, String expected) {
        if (actual == null || expected == null) {
            return false;
        }
        return actual.equals(expected)
                || actual.startsWith(expected + ".")
                || expected.startsWith(actual + ".");
    }

    /** 布尔判定，同名重载全部命中 */
    private static int hookBooleans(XposedModule module, Class<?> cls) {
        int hit = 0;
        for (String name : BOOL) {
            List<Method> targets = find(cls, name, boolean.class);
            if (targets.isEmpty()) continue;
            boolean ok = false;
            for (Method m : targets) {
                try {
                    module.hook(m)
                            .setExceptionMode(ExceptionMode.PROTECTIVE)
                            .setId("vip-bool:" + name)
                            .intercept(chain -> Boolean.TRUE);
                    ok = true;
                } catch (Throwable t) {
                    module.log(Log.WARN, TAG, "挂载失败 " + cls.getName() + "#" + name + " -> " + t);
                }
            }
            if (ok) {
                hit++;
                module.log(Log.INFO, TAG, "[" + cls.getName() + "#" + name + "] -> true");
            }
        }
        return hit;
    }

    /** int / String 常量方法，返回表里的值 */
    private static int hookConstants(XposedModule module, Class<?> cls) {
        int hit = 0;
        for (int i = 0; i < CONST_NAME.length; i++) {
            String name = CONST_NAME[i];
            Object value = CONST_VALUE[i];
            Class<?> ret = (value instanceof Integer) ? int.class : String.class;
            List<Method> targets = find(cls, name, ret);
            if (targets.isEmpty()) continue;
            boolean ok = false;
            for (Method m : targets) {
                try {
                    module.hook(m)
                            .setExceptionMode(ExceptionMode.PROTECTIVE)
                            .setId("vip-const:" + name)
                            .intercept(chain -> value);
                    ok = true;
                } catch (Throwable t) {
                    module.log(Log.WARN, TAG, "挂载失败 " + cls.getName() + "#" + name + " -> " + t);
                }
            }
            if (ok) {
                hit++;
                module.log(Log.INFO, TAG, "[" + cls.getName() + "#" + name + "] -> " + value);
            }
        }
        return hit;
    }

    /** n(Context) 时钟，返回当前秒级时间戳 */
    private static boolean hookClock(XposedModule module, Class<?> cls) {
        Method target = null;
        for (Method m : declared(cls)) {
            if (!"n".equals(m.getName())) continue;
            if (m.getReturnType() != String.class) continue;
            if (target == null) target = m;
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 1 && params[0] == Context.class) {
                target = m;
                break;
            }
        }
        if (target == null) return false;
        try {
            module.hook(target)
                    .setExceptionMode(ExceptionMode.PROTECTIVE)
                    .setId("vip-clock:n")
                    .intercept(chain -> String.valueOf(System.currentTimeMillis() / 1000L));
            module.log(Log.INFO, TAG, "[" + cls.getName() + "#n] -> 当前时间");
            return true;
        } catch (Throwable t) {
            module.log(Log.WARN, TAG, "挂载失败 " + cls.getName() + "#n -> " + t);
            return false;
        }
    }

    /** 按名字 + 返回类型筛选方法 */
    private static List<Method> find(Class<?> cls, String name, Class<?> returnType) {
        List<Method> out = new ArrayList<>(2);
        for (Method m : declared(cls)) {
            if (!m.getName().equals(name)) continue;
            if (m.getReturnType() != returnType) continue;
            out.add(m);
        }
        return out;
    }

    private static Method[] declared(Class<?> cls) {
        try {
            return cls.getDeclaredMethods();
        } catch (Throwable t) {
            return new Method[0];
        }
    }

    /** 只加载不初始化，不触发 clinit */
    private static Class<?> load(String name, ClassLoader cl) {
        if (cl == null) return null;
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            return null;
        }
    }
}
