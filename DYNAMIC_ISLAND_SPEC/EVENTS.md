# EVENTS — الأحداث ومصادر بياناتها

القاعدة: **لا يوجد نشاط بدون مصدر بيانات حقيقي.** الحالة: ✅ منفّذ، ⚠️ جزئي، ❌ غير ممكن/غير منفّذ.

| الحدث | المصدر | الأولوية | الحالة | ملاحظات |
|---|---|---|---|---|
| Incoming Notifications | `NotificationListenerService.onNotificationPosted` | EVT 70 | ✅ | يتجاهل ongoing/summary/transport؛ يعرض أيقونة التطبيق والنص؛ الضغط يفتح contentIntent |
| Music Playback | `MediaSessionManager.getActiveSessions` + `MediaController.Callback` | MUSIC 40 | ✅ | عنوان/فنان/غلاف/تقدم/أزرار؛ يعمل مع أي مشغل يعلن MediaSession |
| Incoming Calls | `ACTION_PHONE_STATE_CHANGED` + `READ_CALL_LOG` (الرقم) + `READ_CONTACTS` (الاسم) | CALL 100 | ✅ | رد/رفض عبر `TelecomManager` (`ANSWER_PHONE_CALLS`) |
| Ongoing Calls | نفس المصدر (OFFHOOK) + مؤقت داخلي | CALL 90 | ✅ | المدة تُحسب من لحظة OFFHOOK |
| Timers | مؤقت داخل التطبيق (`SystemClock.elapsedRealtime`) | TIMER 50 | ✅ | يبدأ من الإعدادات؛ لا يقرأ مؤقت تطبيق الساعة (لا API) |
| Stopwatches | نفس المؤقت (dur=0) | TIMER 50 | ✅ | |
| Charging | `ACTION_POWER_CONNECTED/DISCONNECTED/BATTERY_LOW/BATTERY_CHANGED` + `BatteryManager` | EVT 70 | ✅ | يشمل «مكتملة 100%» |
| Battery | `BatteryManager.BATTERY_PROPERTY_CAPACITY` | EVT | ✅ | |
| AirPods-style Headphones | `ACTION_HEADSET_PLUG` (سلكية)، `ACL_CONNECTED` (بلوتوث) | EVT 70 | ⚠️ | اسم الجهاز فقط؛ **بطارية السماعة غير متاحة** بـ API عام على Android 10 |
| Bluetooth | `BluetoothDevice.ACTION_ACL_*` | EVT 70 | ✅ | |
| Screen Recording | — | — | ❌ | لا API عام على Android 10 لكشف التسجيل؛ لم يُنفَّذ ولا يُدّعى |
| Navigation Activities | إشعارات `ongoing` بفئة `navigation` عبر الـ listener | NAV 55 | ⚠️ | يعمل فقط إن نشر تطبيق الملاحة إشعاراً مستمراً بهذه الفئة |
| Volume / Ringer / Airplane / Wi‑Fi / Torch / Clipboard | broadcasts و`CameraManager.TorchCallback` و`ClipboardManager` | EVT 70 | ✅ | Clipboard: التنبيه فقط بدون قراءة المحتوى (قيد Android 10) |

## دورة حياة النشاط
`put(activity)` ⇒ ActivityStack ⇒ إعادة ترتيب ⇒ `IslandStateMachine.dispatch(ACTIVITY)` ⇒ `IslandView.bind`.
EVT له `ttlMs` ويُحذف تلقائياً. MUSIC/CALL/TIMER/NAV دائمة حتى يعلن المصدر انتهاءها.
