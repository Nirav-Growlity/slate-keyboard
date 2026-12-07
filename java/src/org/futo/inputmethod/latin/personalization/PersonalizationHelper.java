/*
 * Copyright (C) 2013 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.futo.inputmethod.latin.personalization;

import android.content.Context;
import android.util.Log;

import org.futo.inputmethod.latin.common.FileUtils;

import java.io.File;
import java.io.FilenameFilter;
import java.lang.ref.SoftReference;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Helps handle and manage personalized dictionaries such as {@link UserHistoryDictionary}.
 */
public class PersonalizationHelper {
    private static final String TAG = PersonalizationHelper.class.getSimpleName();
    private static final boolean DEBUG = false;

    private static final ConcurrentHashMap<String, SoftReference<UserHistoryDictionary>>
            sLangUserHistoryDictCache = new ConcurrentHashMap<>();

    @Nonnull
    public static UserHistoryDictionary getUserHistoryDictionary(
            final Context context, final Locale locale, @Nullable final String accountName) {
        String lookupStr = locale.toString();
        if (accountName != null) {
            lookupStr += "." + accountName;
        }
        synchronized (sLangUserHistoryDictCache) {
            if (sLangUserHistoryDictCache.containsKey(lookupStr)) {
                final SoftReference<UserHistoryDictionary> ref =
                        sLangUserHistoryDictCache.get(lookupStr);
                final UserHistoryDictionary dict = ref == null ? null : ref.get();
                if (dict != null) {
                    if (DEBUG) {
                        Log.d(TAG, "Use cached UserHistoryDictionary with lookup: " + lookupStr);
                    }
                    dict.reloadDictionaryIfRequired();
                    return dict;
                }
            }
            final UserHistoryDictionary dict = new UserHistoryDictionary(
                    context, locale, accountName);
            sLangUserHistoryDictCache.put(lookupStr, new SoftReference<>(dict));
            return dict;
        }
    }

    public static void removeAllUserHistoryDictionaries(final Context context) {
        synchronized (sLangUserHistoryDictCache) {
            for (final ConcurrentHashMap.Entry<String, SoftReference<UserHistoryDictionary>> entry
                    : sLangUserHistoryDictCache.entrySet()) {
                if (entry.getValue() != null) {
                    final UserHistoryDictionary dict = entry.getValue().get();
                    if (dict != null) {
                        dict.clear();
                    }
                }
            }
            sLangUserHistoryDictCache.clear();
            final File filesDir = context.getFilesDir();
            if (filesDir == null) {
                Log.e(TAG, "context.getFilesDir() returned null.");
                return;
            }
            final boolean filesDeleted = FileUtils.deleteFilteredFiles(
                    filesDir, new DictFilter(UserHistoryDictionary.NAME));
            if (!filesDeleted) {
                Log.e(TAG, "Cannot remove dictionary files. filesDir: " + filesDir.getAbsolutePath()
                        + ", dictNamePrefix: " + UserHistoryDictionary.NAME);
            }
        }
    }

    /**
     * Slate: forgets the user history of one app profile (files named
     * UserHistoryDictionary.<locale>.<account>...), leaving the other profiles alone.
     */
    public static void removeUserHistoryDictionaries(final Context context, final String account) {
        if (account == null || account.isEmpty()) return;
        final String suffix = "." + account;
        synchronized (sLangUserHistoryDictCache) {
            final java.util.HashSet<String> liveLocales = new java.util.HashSet<>();
            final java.util.Iterator<ConcurrentHashMap.Entry<String, SoftReference<UserHistoryDictionary>>> it =
                    sLangUserHistoryDictCache.entrySet().iterator();
            while (it.hasNext()) {
                final ConcurrentHashMap.Entry<String, SoftReference<UserHistoryDictionary>> entry = it.next();
                if (!entry.getKey().endsWith(suffix)) continue;
                final UserHistoryDictionary dict = entry.getValue() == null ? null : entry.getValue().get();
                if (dict != null) {
                    dict.clear(); // rewrites its own file in the background
                    liveLocales.add(entry.getKey().substring(0, entry.getKey().length() - suffix.length()));
                } else {
                    it.remove();
                }
            }
            final File filesDir = context.getFilesDir();
            if (filesDir == null) return;
            final File[] files = filesDir.listFiles();
            if (files == null) return;
            final String prefix = UserHistoryDictionary.NAME + ".";
            for (final File f : files) {
                final String name = f.getName();
                if (!name.startsWith(prefix)) continue;
                // <NAME>.<locale>.<account>[.dict]
                final String rest = name.substring(prefix.length());
                final int dot = rest.indexOf('.');
                if (dot < 0) continue;
                final String afterLocale = rest.substring(dot);
                if (liveLocales.contains(rest.substring(0, dot))) continue;
                if (afterLocale.equals(suffix) || afterLocale.startsWith(suffix + ".")) {
                    FileUtils.deleteRecursively(f);
                }
            }
        }
    }

    private static class DictFilter implements FilenameFilter {
        private final String mName;

        DictFilter(final String name) {
            mName = name;
        }

        @Override
        public boolean accept(final File dir, final String name) {
            return name.startsWith(mName);
        }
    }
}
