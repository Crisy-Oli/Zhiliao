package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;
import com.shatyuka.zhiliao.compat.JacksonConverters;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class SearchAd implements IHook {
    static LinkedList<Method> converts = new LinkedList<>();

    static Field SearchTopTabsItemList_commercialData;
    static Field PresetWords_preset;
    static Field SearchRecommendQuery_content;
    static Field SearchRecommendQuery_commercialData;
    static Field SearchRecommendQuery_recommendQueries;
    static Field HotSearchBean_searchHotList;

    @Override
    public String getName() {
        return "去搜索广告";
    }

    private static Field optionalField(ClassLoader loader, String owner, String field) {
        try {
            return loader.loadClass(owner).getField(field);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        if (Helper.prefs != null &&
                (!Helper.prefs.getBoolean("switch_mainswitch", false)
                 || !Helper.prefs.getBoolean("switch_searchad", true)))
            return;

        converts.clear();
        converts.addAll(JacksonConverters.find(classLoader));
        if (converts.isEmpty())
            throw new ClassNotFoundException("Jackson response converter");

        SearchTopTabsItemList_commercialData = optionalField(classLoader,
                "com.zhihu.android.api.model.SearchTopTabsItemList", "commercialData");
        SearchRecommendQuery_content = optionalField(classLoader,
                "com.zhihu.android.api.model.SearchRecommendQuery", "content");
        SearchRecommendQuery_commercialData = optionalField(classLoader,
                "com.zhihu.android.api.model.SearchRecommendQuery", "commercialData");
        SearchRecommendQuery_recommendQueries = optionalField(classLoader,
                "com.zhihu.android.api.model.SearchRecommendQuery", "recommendQueries");
        PresetWords_preset = optionalField(classLoader,
                "com.zhihu.android.api.model.PresetWords", "preset");
        HotSearchBean_searchHotList = optionalField(classLoader,
                "com.zhihu.android.api.model.HotSearchBean", "searchHotList");
    }

    @Override
    public void hook() throws Throwable {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_searchad", true)) {
                    Object result = param.getResult();
                    if (result != null) {
                        switch (result.getClass().getName()) {
                            case "com.zhihu.android.api.model.SearchTopTabsItemList": {
                                if (SearchTopTabsItemList_commercialData != null)
                                    SearchTopTabsItemList_commercialData.set(result, null);
                                break;
                            }
                            case "com.zhihu.android.api.model.PresetWords": {
                                if (PresetWords_preset != null)
                                    PresetWords_preset.set(result, null);
                                break;
                            }
                            case "com.zhihu.android.api.model.SearchRecommendQuery": {
                                if (SearchRecommendQuery_content != null)
                                    SearchRecommendQuery_content.set(result, null);
                                if (SearchRecommendQuery_commercialData != null)
                                    SearchRecommendQuery_commercialData.set(result, null);
                                if (SearchRecommendQuery_recommendQueries != null)
                                    SearchRecommendQuery_recommendQueries.set(result, null);
                                break;
                            }
                            case "com.zhihu.android.api.model.HotSearchBean": {
                                if (HotSearchBean_searchHotList != null)
                                    HotSearchBean_searchHotList.set(result, null);
                                break;
                            }
                        }
                        param.setResult(result);
                    }
                }
            }
        };
        for (Method convert : converts)
            XposedBridge.hookMethod(convert, hook);
    }
}
