/**
 * 模块入口，由 META-INF/xposed/java_init.list 反射加载。
 * 只在 OurPlay 主进程注入，子进程直接跳过。
 */

package io.github.suyun95.ourplayhook;

import android.util.Log;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class HookEntry extends XposedModule {

    private static final String TAG = "OurPlayHook";

    /** 包名 → 适配的宿主版本 */
    private static final String[][] TARGETS = {
            {"com.excean.gspace", "8.7.9"},
            {"com.excean.splay", "8.7.8"},
    };

    private String processName = "";

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        processName = param.getProcessName();
        log(Log.INFO, TAG, "模块已加载 process=" + processName
                + " framework=" + getFrameworkName() + "-" + getFrameworkVersion()
                + " api=" + getApiVersion());
    }

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        String pkg = param.getPackageName();
        String expectedVersion = null;
        for (String[] target : TARGETS) {
            if (target[0].equals(pkg)) {
                expectedVersion = target[1];
                break;
            }
        }
        if (expectedVersion == null) {
            return;
        }
        if (processName != null && !processName.isEmpty() && !processName.equals(pkg)) {
            log(Log.DEBUG, TAG, "跳过子进程 " + processName);
            return;
        }
        ClassLoader cl = param.getDefaultClassLoader();
        if (cl == null) {
            cl = Thread.currentThread().getContextClassLoader();
        }
        VipHook.install(this, cl, pkg, expectedVersion);
    }
}
