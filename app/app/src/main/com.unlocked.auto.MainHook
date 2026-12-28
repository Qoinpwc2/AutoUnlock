package com.unlocked.auto;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import dalvik.system.DexFile;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class MainHook implements IXposedHookLoadPackage {

    static final String SELF = "com.unlocked.auto";
    static final String TAG = "AutoUnlock: ";
    static volatile ClassLoader CL;
    static XSharedPreferences prefs;
    static boolean dbg = false;
    static boolean booted = false;
    static List<String> dexClasses;
    static final Set<String> SKUS = Collections.synchronizedSet(new LinkedHashSet<String>());
    static final Set<String> seenHooks = Collections.synchronizedSet(new HashSet<String>());

    static void log(String s) { XposedBridge.log(TAG + s); }

    static boolean on(String k) {
        try { return prefs == null || prefs.getBoolean(k, true); }
        catch (Throwable t) { return true; }
    }

    @Override
    public void handleLoadPackage(final LoadPackageParam lp) throws Throwable {
        if (SELF.equals(lp.packageName)) return;
        if ("android".equals(lp.packageName) || "com.android.systemui".equals(lp.packageName)) return;
        CL = lp.classLoader;
        try {
            prefs = new XSharedPreferences(SELF, "cfg");
            prefs.reload();
            dbg = prefs.getBoolean("log", false);
        } catch (Throwable ignored) {}

        if (on("coins") || on("vip")) hookPrefs();
        if (on("ads")) hookAds();

        XC_MethodHook boot = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (booted) return;
                booted = true;
                try { if (on("billing")) hookBilling(lp.packageName); } catch (Throwable t) { log("billing fail " + t); }
                try { deepScan(); } catch (Throwable t) { log("scan fail " + t); }
            }
        };
        try {
            Class<?> instr = XposedHelpers.findClass("android.app.Instrumentation", CL);
            XposedBridge.hookAllMethods(instr, "callApplicationOnCreate", boot);
        } catch (Throwable t) { log("boot hook fail " + t); }
    }

    // ===================== SharedPreferences =====================
    static final Pattern KEY_COIN = Pattern.compile("(?i)(coin|credit|balance|point|diamond|gem|token|wallet|energy|cash)");
    static final Pattern KEY_VIP  = Pattern.compile("(?i)(premium|vip|subscri|adfree|ad_free|no_ads|noads|purchased|is_paid|ispaid|ispro|pro_user|unlimited|unlock|entitle|paid)");
    static final Pattern KEY_BAD  = Pattern.compile("(?i)(seen|shown|first|intro|tutorial|onboard|popup|click|count|time|date|expire|daily|last|step|level|progress)");

    static void hookPrefs() {
        try {
            Class<?> sp = Class.forName("android.app.SharedPreferencesImpl");
            XposedBridge.hookAllMethods(sp, "getBoolean", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!on("vip")) return;
                    String k = String.valueOf(p.args[0]);
                    if (KEY_VIP.matcher(k).find() && !KEY_BAD.matcher(k).find() && Boolean.FALSE.equals(p.getResult())) {
                        if (dbg) log("pref bool " + k + " -> true");
                        p.setResult(Boolean.TRUE);
                    }
                }
            });
            XposedBridge.hookAllMethods(sp, "getInt", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!on("coins")) return;
                    String k = String.valueOf(p.args[0]);
                    if (KEY_COIN.matcher(k).find() && !KEY_BAD.matcher(k).find()) {
                        Object r = p.getResult();
                        if (r instanceof Integer && (Integer) r < 999999) p.setResult(999999);
                    }
                }
            });
            XposedBridge.hookAllMethods(sp, "getLong", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!on("coins")) return;
                    String k = String.valueOf(p.args[0]);
                    if (KEY_COIN.matcher(k).find() && !KEY_BAD.matcher(k).find()) {
                        Object r = p.getResult();
                        if (r instanceof Long && (Long) r < 999999L) p.setResult(999999L);
                    }
                }
            });
            XposedBridge.hookAllMethods(sp, "getString", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!on("vip")) return;
                    String k = String.valueOf(p.args[0]);
                    Object r = p.getResult();
                    if (KEY_VIP.matcher(k).find() && !KEY_BAD.matcher(k).find() && r instanceof String) {
                        String v = (String) r;
                        if ("false".equalsIgnoreCase(v) || "0".equals(v) || "free".equalsIgnoreCase(v)) p.setResult("true");
                    }
                }
            });
        } catch (Throwable t) { log("prefs hook fail " + t); }
    }

    // ===================== Ads =====================
    static final XC_MethodHook KILL = new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) {
            Class<?> rt = ((Method) p.method).getReturnType();
            if (rt == boolean.class) p.setResult(true);
            else if (rt == int.class) p.setResult(1);
            else if (rt == long.class) p.setResult(1L);
            else if (rt == float.class) p.setResult(1F);
            else p.setResult(null);
        }
    };

    static void kill(String cls, String... names) {
        Class<?> c = XposedHelpers.findClassIfExists(cls, CL);
        if (c == null) return;
        for (Method m : c.getDeclaredMethods()) {
            if (Modifier.isAbstract(m.getModifiers()) || Modifier.isNative(m.getModifiers())) continue;
            boolean match = false;
            for (String n : names) if (m.getName().equals(n)) match = true;
            if (!match) continue;
            if (!seenHooks.add("K:" + c.getName() + "#" + m.toString())) continue;
            try { XposedBridge.hookMethod(m, KILL); } catch (Throwable ignored) {}
        }
    }

    static final XC_MethodHook SHOW = new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) {
            try {
                Object self = p.thisObject;
                Object cb = self != null ? findFieldDeep(self, "FullScreenContentCallback", 1) : null;
                if (cb != null) callQuiet(cb, "onAdShowedFullScreenContent");
                Set<Object> cands = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
                if (p.args != null) for (Object a : p.args) if (a != null) cands.add(a);
                if (self != null) {
                    for (Class<?> cc = self.getClass(); cc != null && cc != Object.class; cc = cc.getSuperclass()) {
                        for (Field f : cc.getDeclaredFields()) {
                            try {
                                String tn = f.getType().getName();
                                if (tn.contains("Listener") && (tn.contains("Reward") || tn.contains("Show"))) {
                                    f.setAccessible(true);
                                    Object v = f.get(self);
                                    if (v != null) cands.add(v);
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
                }
                for (Object a : cands) fireCallbacks(a);
                if (cb != null) callQuiet(cb, "onAdDismissedFullScreenContent");
            } catch (Throwable t) { if (dbg) log("show hook err " + t); }
            Class<?> rt = ((Method) p.method).getReturnType();
            if (rt == boolean.class) p.setResult(true);
            else if (rt == int.class) p.setResult(1);
            else p.setResult(null);
        }
    };

    static void hookShowClass(Class<?> c) {
        if (c == null) return;
        for (Method m : c.getDeclaredMethods()) {
            if (!m.getName().equals("show") || Modifier.isAbstract(m.getModifiers()) || Modifier.isNative(m.getModifiers())) continue;
            if (!seenHooks.add("S:" + c.getName() + "#" + m.toString())) continue;
            try { XposedBridge.hookMethod(m, SHOW); } catch (Throwable t) { if (dbg) log("show fail " + m + " " + t); }
        }
    }

    static void hookAds() {
        kill("com.google.android.gms.ads.AdView", "loadAd", "resume", "pause");
        kill("com.google.android.gms.ads.AdLoader", "loadAd");
        kill("com.google.android.gms.ads.interstitial.InterstitialAd", "isLoaded");
        kill("com.google.android.gms.ads.rewarded.RewardedAd", "isLoaded");
        kill("com.google.android.gms.ads.appopen.AppOpenAd", "isLoaded");
        kill("com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd", "isLoaded");
        hookShowClass(XposedHelpers.findClassIfExists("com.google.android.gms.ads.interstitial.InterstitialAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.google.android.gms.ads.rewarded.RewardedAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.google.android.gms.ads.appopen.AppOpenAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd", CL));

        kill("com.google.android.gms.ads.InterstitialAd", "loadAd", "show");
        kill("com.google.android.gms.ads.doubleclick.PublisherInterstitialAd", "loadAd", "show");
        kill("com.google.android.gms.ads.reward.RewardedVideoAd", "isLoaded", "loadAd");

        kill("com.unity3d.ads.UnityAds", "isReady", "isInitialized");
        hookShowClass(XposedHelpers.findClassIfExists("com.unity3d.ads.UnityAds", CL));

        kill("com.applovin.mediation.ads.MaxInterstitialAd", "isReady");
        kill("com.applovin.mediation.ads.MaxAppOpenAd", "isReady");
        kill("com.applovin.mediation.ads.MaxRewardedAd", "isReady");
        kill("com.applovin.mediation.ads.MaxAdView", "loadAd");
        hookShowClass(XposedHelpers.findClassIfExists("com.applovin.mediation.ads.MaxInterstitialAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.applovin.mediation.ads.MaxRewardedAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.applovin.mediation.ads.MaxAppOpenAd", CL));

        kill("com.ironsource.mediationsdk.IronSource", "showInterstitial", "showRewardedVideo", "isInterstitialReady", "isRewardedVideoAvailable");
        kill("com.unity3d.mediation.LevelPlayInterstitialAd", "isAdReady", "loadAd");
        kill("com.unity3d.mediation.LevelPlayRewardedAd", "isAdReady", "loadAd");
        hookShowClass(XposedHelpers.findClassIfExists("com.unity3d.mediation.LevelPlayInterstitialAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.unity3d.mediation.LevelPlayRewardedAd", CL));

        kill("com.facebook.ads.InterstitialAd", "loadAd", "isAdLoaded", "isAdInvalidated");
        kill("com.facebook.ads.RewardedVideoAd", "loadAd", "isAdLoaded");
        kill("com.facebook.ads.AdView", "loadAd");
        hookShowClass(XposedHelpers.findClassIfExists("com.facebook.ads.InterstitialAd", CL));
        hookShowClass(XposedHelpers.findClassIfExists("com.facebook.ads.RewardedVideoAd", CL));

        watchSubclasses();
    }

    static void watchSubclasses() {
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Object r = p.getResult();
                    if (!(r instanceof Class)) return;
                    Class<?> c = (Class<?>) r;
                    if (!c.getName().startsWith("com.google.android.gms.ads")) return;
                    Class<?> sup = c.getSuperclass();
                    if (sup == null) return;
                    String sn = sup.getName();
                    if (sn.equals("com.google.android.gms.ads.interstitial.InterstitialAd")
                            || sn.equals("com.google.android.gms.ads.appopen.AppOpenAd")
                            || sn.equals("com.google.android.gms.ads.rewarded.RewardedAd")
                            || sn.equals("com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd")) {
                        hookShowClass(c);
                    }
                }
            });
        } catch (Throwable t) { log("watch fail " + t); }
    }

    // ===================== Fake callbacks =====================
    static void callQuiet(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                m.invoke(o);
                return;
            } catch (NoSuchMethodException e) { }
            catch (Throwable ignored) { return; }
        }
    }

    static void fireCallbacks(Object a) {
        if (a == null || a instanceof String || a instanceof Number || a instanceof Boolean
                || a instanceof Context || a instanceof Method || a instanceof Field) return;
        try {
            for (Method m : a.getClass().getMethods()) {
                if (Modifier.isStatic(m.getModifiers())) continue;
                String low = m.getName().toLowerCase();
                if (!(low.contains("reward") || low.contains("complete") || low.contains("success") || low.contains("earned"))) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length > 3) continue;
                Object[] vals = new Object[pt.length];
                boolean ok = true;
                for (int i = 0; i < pt.length; i++) {
                    Class<?> t = pt[i];
                    if (t == String.class) vals[i] = "";
                    else if (t == boolean.class) vals[i] = Boolean.TRUE;
                    else if (t == int.class) vals[i] = 100;
                    else if (t == long.class) vals[i] = 100L;
                    else if (t.isEnum()) vals[i] = enumConst(t, "complet");
                    else if (t.isInterface()) vals[i] = makeProxyFor(t);
                    else { ok = false; break; }
                }
                if (!ok) continue;
                try { m.setAccessible(true); m.invoke(a, vals); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    static Object enumConst(Class<?> ec, String prefer) {
        Object[] cs = ec.getEnumConstants();
        if (cs == null || cs.length == 0) return null;
        for (Object c : cs) if (String.valueOf(c).toLowerCase().contains(prefer)) return c;
        return cs[0];
    }

    static Object makeProxyFor(Class<?> iface) {
        if (iface == null || !iface.isInterface()) return null;
        try {
            return Proxy.newProxyInstance(CL, new Class<?>[]{iface}, new InvocationHandler() {
                @Override public Object invoke(Object proxy, Method m, Object[] a) {
                    String n = m.getName();
                    if (n.equals("getAmount")) return 100;
                    if (n.equals("getType") || n.equals("getLabel") || n.equals("getCurrency")) return "coins";
                    Class<?> rt = m.getReturnType();
                    if (rt == boolean.class) return Boolean.TRUE;
                    if (rt == int.class) return 100;
                    if (rt == long.class) return 100L;
                    if (rt == String.class) return "coins";
                    return null;
                }
            });
        } catch (Throwable t) { return null; }
    }

    static Object findFieldDeep(Object obj, String typePart, int depth) {
        if (obj == null || depth < 0) return null;
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                try {
                    if (f.getType().getName().contains(typePart)) {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (v != null) return v;
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (depth == 0) return null;
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                try {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    String tn = f.getType().getName();
                    if (tn.startsWith("java.") || tn.startsWith("android.") || tn.startsWith("androidx.")) continue;
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v != null) {
                        Object r = findFieldDeep(v, typePart, depth - 1);
                        if (r != null) return r;
                    }
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    // ===================== Billing =====================
    static void hookBilling(final String pkg) {
        int hooked = 0;
        for (String cn : allClasses()) {
            if (!cn.startsWith("com.android.billingclient.api.") || !cn.contains("BillingClient")) continue;
            Class<?> c = load(cn);
            if (c == null) continue;
            for (final Method m : c.getDeclaredMethods()) {
                if (Modifier.isAbstract(m.getModifiers()) || Modifier.isNative(m.getModifiers())) continue;
                final String mn = m.getName();
                try {
                    if (mn.equals("queryPurchasesAsync") || mn.equals("queryPurchaseHistoryAsync")) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override protected void beforeHookedMethod(MethodHookParam p) {
                                if (p.args == null) return;
                                for (int i = 0; i < p.args.length; i++) {
                                    Object a = p.args[i];
                                    if (a != null && isListener(a)) p.args[i] = wrapListener(a, pkg);
                                }
                            }
                        });
                        hooked++;
                    } else if (mn.equals("queryProductDetailsAsync")) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override protected void beforeHookedMethod(MethodHookParam p) {
                                Set<String> found = new LinkedHashSet<>();
                                harvest(p.args, found, 4, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()));
                                SKUS.addAll(found);
                                if (dbg) log("skus=" + SKUS);
                            }
                        });
                        hooked++;
                    } else if (mn.equals("launchBillingFlow")) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override protected void beforeHookedMethod(MethodHookParam p) {
                                try {
                                    Set<String> found = new LinkedHashSet<>();
                                    harvest(p.args, found, 4, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()));
                                    String sku = pickSku(found);
                                    SKUS.addAll(found);
                                    Object result = okResult();
                                    Object purchase = fakePurchase(pkg, sku);
                                    Object listener = findFieldDeep(p.thisObject, "PurchasesUpdatedListener", 1);
                                    if (listener != null && purchase != null) {
                                        List<Object> one = new ArrayList<>();
                                        one.add(purchase);
                                        invokeListener(listener, "onPurchasesUpdated", result, one);
                                    }
                                    p.setResult(result);
                                } catch (Throwable t) { log("launch err " + t); }
                            }
                        });
                        hooked++;
                    } else if (mn.equals("acknowledgePurchase") || mn.equals("consumeAsync")) {
                        final boolean consume = mn.equals("consumeAsync");
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override protected void beforeHookedMethod(MethodHookParam p) {
                                try {
                                    Object result = okResult();
                                    if (p.args != null) {
                                        for (Object a : p.args) {
                                            if (a != null && isListener(a)) {
                                                if (consume) invokeListener(a, "onConsumeResponse", result, "autounlock");
                                                else invokeListener(a, "onAcknowledgePurchaseResponse", result);
                                            }
                                        }
                                    }
                                    p.setResult(null);
                                } catch (Throwable t) { if (dbg) log("ack err " + t); }
                            }
                        });
                        hooked++;
                    }
                } catch (Throwable ignored) {}
            }
        }
        Class<?> bres = XposedHelpers.findClassIfExists("com.android.billingclient.api.BillingResult", CL);
        if (bres != null) {
            XposedBridge.hookAllMethods(bres, "getResponseCode", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) { p.setResult(0); }
            });
        }
        if (dbg) log("billing hooks=" + hooked + " skus=" + SKUS);
    }

    static String pickSku(Set<String> found) {
        for (String s : found) if (SKUS.contains(s)) return s;
        if (!found.isEmpty()) return found.iterator().next();
        if (!SKUS.isEmpty()) return SKUS.iterator().next();
        return "premium";
    }

    static boolean isListener(Object o) {
        try {
            for (Class<?> i : o.getClass().getInterfaces()) if (i.getName().contains("Listener")) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    static void invokeListener(Object listener, String method, Object... args) {
        for (Method m : listener.getClass().getMethods()) {
            if (!m.getName().equals(method)) continue;
            try { m.setAccessible(true); m.invoke(listener, args); } catch (Throwable ignored) {}
            return;
        }
    }

    static Object wrapListener(final Object orig, final String pkg) {
        try {
            Class<?>[] itfs = orig.getClass().getInterfaces();
            if (itfs == null || itfs.length == 0) return orig;
            Set<Class<?>> all = new LinkedHashSet<>();
            for (Class<?> i : itfs) { all.add(i); for (Class<?> s : i.getInterfaces()) all.add(s); }
            final Class<?>[] arr = all.toArray(new Class<?>[0]);
            return Proxy.newProxyInstance(CL, arr, new InvocationHandler() {
                @Override public Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
                    try {
                        String n = m.getName();
                        if (n.startsWith("onQuery") || n.toLowerCase().contains("history")) {
                            List<Object> fakes = fakePurchases(pkg);
                            if (a != null) for (int i = 0; i < a.length; i++) if (a[i] instanceof List) a[i] = fakes;
                        }
                    } catch (Throwable ignored) {}
                    try { m.setAccessible(true); return m.invoke(orig, a); }
                    catch (InvocationTargetException e) { throw e.getCause(); }
                }
            });
        } catch (Throwable t) { if (dbg) log("wrap fail " + t); return orig; }
    }

    static List<Object> fakePurchases(String pkg) {
        List<Object> list = new ArrayList<>();
        Set<String> skus = new LinkedHashSet<>(SKUS);
        skus.add("premium"); skus.add("vip"); skus.add("pro"); skus.add("subscription"); skus.add("remove_ads");
        for (String s : skus) {
            Object p = fakePurchase(pkg, s);
            if (p != null) list.add(p);
        }
        return list;
    }

    static Object fakePurchase(String pkg, String sku) {
        try {
            Class<?> pc = XposedHelpers.findClass("com.android.billingclient.api.Purchase", CL);
            String json = "{\"orderId\":\"GPA.0000-0000-0000-00000\",\"packageName\":\"" + pkg
                    + "\",\"productId\":\"" + sku + "\",\"purchaseTime\":" + System.currentTimeMillis()
                    + ",\"purchaseState\":0,\"purchaseToken\":\"fake-token-autounlock\",\"acknowledged\":true,\"autoRenewing\":true}";
            for (Constructor<?> c : pc.getDeclaredConstructors()) {
                Class<?>[] t = c.getParameterTypes();
                try {
                    if (t.length == 2 && t[0] == String.class && t[1] == String.class) {
                        c.setAccessible(true); return c.newInstance(json, "sig");
                    }
                    if (t.length == 1 && t[0] == String.class) {
                        c.setAccessible(true); return c.newInstance(json);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) { if (dbg) log("purchase err " + t); }
        return null;
    }

    static Object okResult() {
        try {
            Class<?> c = XposedHelpers.findClass("com.android.billingclient.api.BillingResult", CL);
            try {
                Object b = c.getMethod("newBuilder").invoke(null);
                Class<?> bcl = b.getClass();
                bcl.getMethod("setResponseCode", int.class).invoke(b, 0);
                try { bcl.getMethod("setDebugMessage", String.class).invoke(b, "ok"); } catch (Throwable ignored) {}
                return bcl.getMethod("build").invoke(b);
            } catch (Throwable ignored) {}
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                Class<?>[] t = k.getParameterTypes();
                if (t.length == 2 && t[0] == int.class && t[1] == String.class) {
                    k.setAccessible(true); return k.newInstance(0, "ok");
                }
            }
        } catch (Throwable t) { if (dbg) log("result err " + t); }
        return null;
    }

    static void harvest(Object o, Set<String> out, int depth, Set<Object> seen) {
        if (o == null || depth < 0 || out.size() > 40) return;
        if (o instanceof String) {
            String s = (String) o;
            if (s.length() >= 2 && s.length() <= 64 && s.matches("[A-Za-z][A-Za-z0-9_.\\-]*")
                    && !s.equalsIgnoreCase("inapp") && !s.equalsIgnoreCase("subs")) out.add(s);
            return;
        }
        if (o instanceof Object[]) { for (Object x : (Object[]) o) harvest(x, out, depth - 1, seen); return; }
        if (o instanceof Iterable) { for (Object x : (Iterable<?>) o) harvest(x, out, depth - 1, seen); return; }
        if (o instanceof Number || o instanceof Boolean) return;
        String cn = o.getClass().getName();
        if (cn.startsWith("java.") || cn.startsWith("android.") || cn.startsWith("androidx.")) return;
        if (!seen.add(o)) return;
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    String fn = f.getName().toLowerCase();
                    if (v instanceof String && (fn.contains("product") || fn.contains("sku") || fn.contains("plan") || fn.contains("id"))) {
                        harvest(v, out, depth, seen);
                    } else if (v != null && !f.getType().isPrimitive() && !(v instanceof Number) && !(v instanceof Boolean)) {
                        harvest(v, out, depth - 1, seen);
                    }
                } catch (Throwable ignored) {}
            }
        }
    }

    // ===================== Deep scan =====================
    static final Pattern CLASS_P = Pattern.compile("(?i)(premium|vip|subscri|unlock|coin|credit|balance|wallet|reward|adfree|noads|paywall|entitle|billing|purchase|store|ads|interstitial|rewarded)");
    static final Pattern SKIP_P = Pattern.compile("^(android|androidx|java|javax|kotlin|kotlinx|dalvik|org\\.jetbrains|org\\.intellij|org\\.apache|com\\.google\\.android\\.gms|com\\.android\\.billingclient|com\\.google\\.firebase|com\\.google\\.android\\.material|com\\.google\\.common|com\\.google\\.gson|com\\.bumptech|okhttp3|retrofit2|io\\.reactivex|com\\.squareup|com\\.facebook\\.ads|com\\.unity3d|com\\.applovin|com\\.ironsource|com\\.startapp)");
    static final Pattern M_VIP = Pattern.compile("(?i)^(is|has|get|check|should)?(user|current|app|account)?(premium|vip|pro|subscribed|subscriber|adfree|adsfree|noads|unlocked|owned|purchased|paid|member|entitled)(user|active|status|state|account|flag)?$");
    static final Pattern M_CAN = Pattern.compile("(?i)^can(watch|open|unlock|play|view|access|use|proceed|afford)$|^(hasEnough|enough)(coins?|credits?|balance|points?|money)$");
    static final Pattern M_COIN = Pattern.compile("(?i)^(get|load|fetch|read|current)?(user|wallet)?(coins?|credits?|balance|points?|diamonds?|gems?|tokens?|coinbalance|coincount|creditcount|coinamount|creditbalance|money)$");
    static final Pattern M_AD = Pattern.compile("(?i)^(is|has)(interstitial|rewarded|rewardedvideo|appopen|ad|ads)(loaded|ready|available)?$");

    static final XC_MethodHook TRUE_HOOK = new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) { p.setResult(Boolean.TRUE); }
    };
    static final XC_MethodHook NUM_HOOK = new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) {
            Class<?> rt = ((Method) p.method).getReturnType();
            if (rt == long.class) p.setResult(999999L);
            else p.setResult(999999);
        }
    };

    static void deepScan() {
        long t0 = System.currentTimeMillis();
        int hb = 0, hn = 0, ha = 0;
        List<String> all = allClasses();
        for (String cn : all) {
            if (SKIP_P.matcher(cn).find()) continue;
            if (!CLASS_P.matcher(cn).find()) continue;
            Class<?> c = load(cn);
            if (c == null) continue;
            for (Method m : c.getDeclaredMethods()) {
                if (Modifier.isAbstract(m.getModifiers()) || Modifier.isNative(m.getModifiers())) continue;
                Class<?> rt = m.getReturnType();
                String n = m.getName();
                try {
                    if (rt == boolean.class && on("vip") && (M_CAN.matcher(n).matches()
                            || (M_VIP.matcher(n).matches() && m.getParameterTypes().length <= 2))) {
                        if (seenHooks.add("T:" + c.getName() + "#" + m.getName())) { XposedBridge.hookMethod(m, TRUE_HOOK); hb++; }
                    } else if (rt == boolean.class && on("ads") && M_AD.matcher(n).matches() && m.getParameterTypes().length <= 1) {
                        if (seenHooks.add("A:" + c.getName() + "#" + m.getName())) { XposedBridge.hookMethod(m, TRUE_HOOK); ha++; }
                    } else if ((rt == int.class || rt == long.class) && on("coins") && M_COIN.matcher(n).matches() && m.getParameterTypes().length <= 2) {
                        if (seenHooks.add("N:" + c.getName() + "#" + m.getName())) { XposedBridge.hookMethod(m, NUM_HOOK); hn++; }
                    }
                } catch (Throwable ignored) {}
            }
        }
        log("scan done bool=" + hb + " num=" + hn + " adready=" + ha + " classes=" + all.size() + " in " + (System.currentTimeMillis() - t0) + "ms");
    }

    static Class<?> load(String cn) {
        try { return Class.forName(cn, false, CL); } catch (Throwable t) { return null; }
    }

    static List<String> allClasses() {
        if (dexClasses != null && !dexClasses.isEmpty()) return dexClasses;
        List<String> out = new ArrayList<>();
        try {
            Class<?> at = XposedHelpers.findClass("android.app.ActivityThread", CL);
            Object app = XposedHelpers.callStaticMethod(at, "currentApplication");
            if (app != null) {
                ApplicationInfo ai = ((Context) app).getApplicationInfo();
                List<String> paths = new ArrayList<>();
                if (ai.sourceDir != null) paths.add(ai.sourceDir);
                if (ai.splitSourceDirs != null) for (String s : ai.splitSourceDirs) paths.add(s);
                for (String path : paths) {
                    try {
                        DexFile df = new DexFile(new File(path));
                        Enumeration<String> en = df.entries();
                        while (en.hasMoreElements()) out.add(en.nextElement());
                    } catch (Throwable t) { log("dex fail " + path + " " + t); }
                }
            }
        } catch (Throwable t) { log("classes fail " + t); }
        if (!out.isEmpty()) dexClasses = out;
        return out;
    }
}
