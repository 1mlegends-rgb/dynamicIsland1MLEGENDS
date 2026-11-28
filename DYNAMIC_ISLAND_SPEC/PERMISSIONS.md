# PERMISSIONS — الصلاحيات وقيود Android 10

| الصلاحية | الوظيفة | كيف تُطلب | قيود Android 10 / EMUI |
|---|---|---|---|
| `SYSTEM_ALERT_WINDOW` | رسم الجزيرة فوق التطبيقات | `ACTION_MANAGE_OVERLAY_PERMISSION` (شاشة إعدادات) | لا تظهر فوق شاشة القفل ولا على بعض الشاشات الآمنة (FLAG_SECURE) |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | قراءة الإشعارات + الوصول لجلسات الوسائط | `ACTION_NOTIFICATION_LISTENER_SETTINGS` | EMUI قد يقتل الخدمة؛ يلزم استثناء البطارية والتشغيل التلقائي |
| MediaSession access | `getActiveSessions` | يتطلب أن يكون الـ listener مفعّلاً (نمرّر ComponentName له) | بدون إذن الإشعارات يرمي `SecurityException` (نلتقطه) |
| `FOREGROUND_SERVICE` | إبقاء الخدمة حية | تُعلن في Manifest | Android 10: `startForegroundService` ثم `startForeground` خلال 5s؛ لا تُشترط أنواع FGS |
| `POST_NOTIFICATIONS` | إشعار الخدمة الأمامية | — | **غير مطلوبة على Android 10** (تبدأ من 13)، لذلك لم تُعلن |
| Battery access | نسبة البطارية | لا تحتاج صلاحية (`BatteryManager`) | — |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | منع قتل الخدمة | `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | EMUI يضيف قوائم «التشغيل التلقائي» اليدوية |
| `READ_PHONE_STATE` | حالة المكالمة | runtime | — |
| `READ_CALL_LOG` | **رقم المتصل** | runtime | منذ Android 9 لا يصل الرقم في `PHONE_STATE` بدونها |
| `READ_CONTACTS` | اسم المتصل | runtime | اختيارية؛ بدونها يظهر الرقم |
| `ANSWER_PHONE_CALLS` | رد/رفض من الجزيرة | runtime | تعمل `acceptRingingCall/endCall` ضمن قيود الجهاز |
| `BLUETOOTH` | اسم جهاز البلوتوث | normal (تُمنح تلقائياً) | — |
| `RECEIVE_BOOT_COMPLETED` | تشغيل تلقائي | normal | EMUI يحتاج السماح اليدوي «التشغيل التلقائي» |
| `BIND_DEVICE_ADMIN` (force-lock) | قفل الشاشة بضغطتين | `ACTION_ADD_DEVICE_ADMIN` | يجب إلغاء التفعيل قبل حذف التطبيق |
| **Usage Access** | — | **غير مستخدمة** | لا حاجة؛ لا نراقب التطبيق الأمامي |
| **Accessibility** | — | **غير مستخدمة** | لا مبرر حقيقي: كل المصادر لها APIs رسمية أخف وأقل خطراً |

مبدأ: لا نطلب صلاحية بلا ميزة فعلية تستخدمها. زر «منح كل الصلاحيات» في الإعدادات يمشي خطوة بخطوة ولا يتجاوز أي حماية.
