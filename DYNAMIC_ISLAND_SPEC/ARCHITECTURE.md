# ARCHITECTURE — هندسة 1MLEGENDS Dynamic Island Ultimate

> الهدف: محاكاة سلوك Dynamic Island على Android 10 (EMUI 12) بدون Google Services.
> هذا ليس نسخاً لكود Apple (المغلق)؛ هو إعادة بناء من السلوك البصري المعروف علناً.

## 1. كيف تعمل Dynamic Island في iPhone (مفهومياً)
- **Live Activities** تُغذّي الجزيرة بمحتوى من التطبيقات، ونظام SystemUI يرتّبها حسب الأولوية.
- للجزيرة حالات عرض: Compact (leading + trailing)، Minimal (فقاعة)، Expanded (leading/trailing/center/bottom).
- الانتقالات بين الحالات تتم بـ **spring physics** مع تحوّل الشكل (morph) والمحتوى معاً.

## 2. ما يمكن بناؤه على Android
لا يوجد وصول لـ SystemUI ولا API لـ Live Activities. لذلك نبني **نظاماً موازياً**:

```
مصادر بيانات حقيقية ──► ActivityStack ──► IslandStateMachine ──► IslandView
(Notification/Media/                (أولويات + TTL)   (الحالة المشتقة)    │
 Battery/Telephony/...)                                                  ▼
                                                              IslandMotion (Springs)
                                                              ContentLayer ×2 (crossfade)
```

## 3. الطبقات (package `com.legends1m.island` و `…island.engine`)
| الطبقة | الملف | المسؤولية |
|---|---|---|
| Model | `engine/Model.kt` | `LiveActivity`, `Kind`, `IslandState`, `Event` |
| Arbitration | `engine/ActivityStack.kt` | تجميع الأنشطة، الأولوية، TTL، اختيار primary/secondary، pin |
| State Machine | `engine/IslandStateMachine.kt` | الانتقالات الصريحة بين الحالات (انظر STATES.json) |
| Physics | `engine/IslandMotion.kt` | 4 springs: width/height/radius/bubble + تنسيق + ملاحقة السرعة |
| Rendering | `IslandView.kt` | الرسم، القناع المستدير، الفقاعة، اللمس والسحب التفاعلي |
| Content | `ContentLayer.kt` | تخطيط leading/center/trailing/bottom لكل نشاط |
| Integration | `IslandService.kt`, `NotifListener.kt` | Overlay + مصادر البيانات الحقيقية |
| UI | `SettingsActivity.kt`, `GlassUi.kt` | الإعدادات بأسلوب Liquid Glass |

## 4. قرارات هندسية
1. **Overlay Window واحدة** `TYPE_APPLICATION_OVERLAY` بحجم القناع الحالي (تتغير كل إطار) حتى لا تحجب اللمس أسفلها.
2. **القناع (mask) لا المحتوى هو الذي يتحرك**: المحتوى يُخطَّط مرة واحدة بحجمه النهائي ثم يُقصّ بقناع مستدير يتحول بالـ springs (لا إعادة قياس كل إطار).
3. **الحالة مشتقة وليست عشوائية**: `state = f(event, ctx)` حيث ctx = (hidden, primaryId, hasSecondary, forceExpand).
4. **التفاعل متقطع بأمان (interruptible)**: أي حدث جديد يعيد توجيه الـ springs مع الاحتفاظ بالسرعة الحالية.
5. **لا بيانات وهمية**: كل نشاط له مصدر حقيقي (انظر EVENTS.md). الأزرار التجريبية في الإعدادات موسومة بـ«تجربة» وتمر عبر نفس المسار.
6. **مكتبة وحيدة**: `androidx.dynamicanimation` (محلية، لا تعتمد على GMS).
