# SYSTEM CONTROL MOBILE

Нативное Android-приложение для диагностики устройства. Первая версия показывает доступные Android сведения об устройстве, аккумуляторе и хранилище.

## Технологии
- Kotlin
- Jetpack Compose / Material 3
- Gradle
- JUnit 4

## Сборка
Требуется JDK 17 и Gradle 8.9:
```bash
gradle test
gradle assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions запускает тесты, собирает debug APK и публикует его как artifact.

## Ограничения
Приложение не использует root и не получает доступ к приватным данным других приложений. Android ограничивает очистку чужих кэшей и управление фоновыми процессами. Недоступные датчики показываются как «Нет данных».
