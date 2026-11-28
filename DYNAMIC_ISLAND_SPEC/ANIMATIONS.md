# ANIMATIONS — توثيق الحركة

كل القيم أدناه هي ما نفّذه الكود فعلاً في `IslandMotion.kt`/`IslandView.kt`.
`mult = (250 + speed×7) / 600` (speed من الإعدادات 0..100، الافتراضي 50 ⇒ mult = 1). الـ stiffness النهائي = stiffness × mult.

## 1. الحالات (Presentation States)
| الحالة | الوصف | الأبعاد (الافتراضية) |
|---|---|---|
| HIDDEN | مخفية (الوضع الأفقي) | 1×1، alpha 0 |
| IDLE | قرص أسود فارغ | W=126dp, H=34dp, r=H/2 |
| COMPACT | leading (أيقونة) + trailing (موجة/نص قصير) | (W+96)dp × H |
| MINIMAL (bubble) | نشاط ثانوي كفقاعة دائرية بجانب الجزيرة | قطر = H، تظهر مع COMPACT_BUBBLE |
| EXPANDED | مناطق leading / center / trailing / bottom | 350dp × (76 + 48 إن وُجدت أزرار + 12 إن وُجد شريط تقدم) |

### مناطق EXPANDED
- **Leading**: صورة الألبوم/أيقونة التطبيق (56dp) أو glyph.
- **Center**: العنوان + السطر الثاني (حتى 3 أسطر).
- **Trailing**: موجة الصوت أو نص مساعد (مدة، نسبة).
- **Bottom**: شريط التقدم + أزرار التحكم.

## 2. Spring Physics
| الاسم | الاستخدام | Width K/ζ | Height K/ζ | Radius K/ζ | Bubble K/ζ | تأخير التابع |
|---|---|---|---|---|---|---|
| EXPAND | compact/idle → expanded | 380/0.72 | 330/0.74 | 300/0.90 | 520/0.60 | 30ms (العرض يقود) |
| COLLAPSE | expanded → compact/idle | 560/0.86 | 600/0.86 | 420/0.95 | 520/0.60 | 30ms (الارتفاع يقود) |
| MORPH | idle↔compact، compact↔bubble، تغيير حجم | 520/0.78 | 520/0.78 | 520/0.90 | 520/0.60 | 0 |
| SHOW | hidden → أي حالة | 450/0.85 | 450/0.85 | 450/0.85 | 450/0.85 | 0 |
| HIDE | أي حالة → hidden | 700/1.0 | 700/1.0 | 700/1.0 | 700/1.0 | 0 |

ζ < 1 ⇒ overshoot خفيف (هو «Notification Pop» و«Island Expand» الحي).

## 3. Shape Interpolation / Corner Radius Morphing
Radius له spring مستقل: `r = min(H/2, 44dp × r%)`. القرص (H=34) يبقى capsule كاملاً، وفي EXPANDED يصبح ≈44dp. بسبب الـ spring المستقل يتحول الشكل بسلاسة بين capsule ومستطيل مستدير بدل القفز.

## 4. Animation Coordination
- **التوسع**: العرض يبدأ فوراً، الارتفاع يتبعه بعد 30ms (إحساس «يتمدد ثم يتنفس»).
- **الانكماش**: الارتفاع يقود والعرض يتبعه.
- الـ radius والـ bubble يبدآن مع القائد.

## 5. Content Transitions (Content Morphing)
طبقتان `ContentLayer` (front/back):
1. الطبقة القديمة: alpha→0 وscale→0.9 خلال 110ms.
2. الجديدة: تُجهَّز بحجمها النهائي، alpha=0 وscale=0.9، وبعد 60ms:
   - alpha: spring K=700, ζ=1.0
   - scale: spring K=500, ζ=0.65 (يعطي pop خفيف)
3. التحديثات داخل نفس النشاط (ثوانٍ، تقدم، عنوان) تُطبَّق في المكان بدون crossfade.
مفتاح الهوية: `activityId | kind | expanded`.

## 6. Opacity / Scale
- Opacity الجزيرة نفسها: 180ms عند HIDDEN/IDLE المخفية.
- Touch Feedback: DOWN ⇒ scale 0.96 (120ms)؛ UP ⇒ 1.0 مع OvershootInterpolator(2.5) 280ms.

## 7. Gesture Handling (تفاعل مدفوع باللمس)
- سحب لأسفل على COMPACT، أو لأعلى على EXPANDED: تبدأ `dragging` بعد تجاوز touch slop.
- progress `p = Δy / |ΔH|`، مع مقاومة مطاطية: p<0 ⇒ ×0.2، p>1 ⇒ 1+(p−1)×0.25.
- أثناء السحب: لا springs؛ `IslandMotion.dragTo` يضبط w/h/r/bubble مباشرة بالاستيفاء الخطي بين الحالتين.
- المحتوى: الحالي alpha = 1−1.6p، والهدف alpha = 1.6(p−0.3) (clamped).
- عند الإفلات: **commit** إن `p>0.4` أو `|v|>900 px/s` باتجاه الهدف؛ وإلا يرجع بالـ springs.
- سرعة الإفلات تُمرَّر كـ initial velocity للـ springs (ارتفاع = v، عرض = v×Δw/Δh) ⇒ استمرارية فيزيائية.
- ضغط مطوّل (450ms): haptic + فتح التطبيق. ضغطتان على IDLE: قفل الشاشة.

## 8. Interruptions & Priority
- **Interruption**: `SpringAnimation.animateToFinalPosition` يعيد التوجيه مع الحفاظ على السرعة؛ التأخير المعلّق للتابع يُلغى ويُطبَّق الهدف الجديد فوراً.
- **Simultaneous events**: ActivityStack يرتّب بالأولوية: CALL(ring)=100 > CALL=90 > EVT=70 > NAV=55 > TIMER=50 > MUSIC=40. الأعلى primary، والثاني الدائم يظهر كفقاعة (MINIMAL).
- النشاط العابر (EVT) له TTL ويرجع النظام للنشاط السابق تلقائياً.
- تعارض الإيماءات مع الأحداث: الحدث الجديد يبدّل primary؛ إن كان السحب جارياً يُكمل الإيماءة بصرياً ثم يُعاد التقييم عند الإفلات.

## 9. Timing summary
| الحدث | المدة التقريبية |
|---|---|
| Expand | ≈ 350–450ms (مع overshoot) |
| Collapse | ≈ 250–320ms |
| Content swap | 110ms خروج + 60ms تأخير + ≈ 250ms دخول |
| Auto-collapse | 8s افتراضياً (قابل للتعديل 0–30) |
| TTL للأحداث العابرة | 1.8s (صوت) … 6s (مؤقت) |
