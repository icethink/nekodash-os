// ダッシュボード専用 Firefox の設定（起動時に毎回プロファイルへコピーされる）
user_pref("browser.shell.checkDefaultBrowser", false);
user_pref("browser.startup.homepage_override.mstone", "ignore");
user_pref("browser.aboutwelcome.enabled", false);
user_pref("datareporting.policy.dataSubmissionEnabled", false);
user_pref("datareporting.healthreport.uploadEnabled", false);
user_pref("toolkit.telemetry.reportingpolicy.firstRun", false);
user_pref("browser.sessionstore.resume_from_crash", false);
user_pref("browser.sessionstore.max_resumed_crashes", 0);
user_pref("app.update.enabled", false);
user_pref("extensions.update.enabled", false);
user_pref("browser.tabs.warnOnClose", false);
user_pref("dom.disable_open_during_load", true);
user_pref("browser.gesture.swipe.left", "");
user_pref("browser.gesture.swipe.right", "");
user_pref("ui.popup.disable_autohide", false);
// 古い端末なので重い機能は切る
user_pref("gfx.webrender.software", true);
user_pref("layers.acceleration.disabled", true);
user_pref("media.autoplay.default", 5);
user_pref("browser.cache.disk.enable", false);
user_pref("browser.sessionhistory.max_total_viewers", 0);
// file:// のページから天気 API を読めるようにする
user_pref("security.fileuri.strict_origin_policy", false);
