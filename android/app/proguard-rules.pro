# kotlinx.serialization: сохраняем сгенерированные сериализаторы моделей API.
-keepclassmembers @kotlinx.serialization.Serializable class ru.osnova.academy.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ru.osnova.academy.** {
    kotlinx.serialization.KSerializer serializer(...);
}
