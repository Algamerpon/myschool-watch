# Правила ProGuard нужны только для release-сборки.
# Модель данных сериализуется Gson через рефлексию — её нельзя переименовывать.
-keep class ru.mojashkola.watch.shared.model.** { *; }
-keepattributes Signature
-keepattributes *Annotation*
