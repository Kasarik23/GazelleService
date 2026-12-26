# Gazelle Service — Android

Приложение для единого автопарка ГАЗель Бизнес: водитель создаёт заявку, механик принимает и ведёт ремонт, руководитель управляет пользователями и автомобилями.

## Стек
- Kotlin + Jetpack Compose
- Firebase Authentication
- Cloud Firestore (локальный кэш Android SDK)
- Firebase Storage для фотографий
- Firebase Cloud Functions для защищённого создания аккаунтов
- GitHub Actions для облачной сборки APK без Android Studio

## Сборка APK через GitHub с телефона
1. Создайте на GitHub пустой репозиторий `GazelleService`.
2. Загрузите в него содержимое этой папки так, чтобы `settings.gradle.kts`, `build.gradle.kts`, `app/` и `.github/` находились в корне репозитория.
3. Откройте вкладку **Actions** и разрешите запуск GitHub Actions, если GitHub попросит.
4. После отправки кода в ветку `main` workflow **Android APK** автоматически соберёт debug APK.
5. Откройте завершённый запуск workflow → **Artifacts** → `GazelleService-debug-apk`, скачайте архив и извлеките APK на телефон.

Для ручной сборки: Actions → Android APK → Run workflow.

## Подключение Firebase
1. Создайте проект в Firebase Console.
2. Добавьте Android-приложение с package name `ru.gazelleservice`.
3. Скачайте `google-services.json` и добавьте его в `app/google-services.json`.
4. Включите Authentication (Email/Password), Cloud Firestore и Storage.
5. Разверните `firestore.rules`, `storage.rules` и Cloud Functions из папки `firebase/` через Firebase CLI.

## Первый руководитель
Первого руководителя нужно создать доверенным администратором проекта, а не открытой регистрацией в приложении. После создания Firebase Auth пользователя назначьте ему custom claim `role=MANAGER` через Admin SDK/защищённую административную среду и создайте документ `users/{uid}` с полями `uid`, `fullName`, `role: "MANAGER"`, `active: true`. Не публикуйте сервисный ключ в GitHub или APK.

## Структура Firestore
- `users/{uid}` — профиль, роль и назначенные автомобили.
- `vehicles/{vehicleId}` — автомобиль ГАЗель Бизнес, госномер, VIN, закреплённый водитель.
- `repairRequests/{requestId}` — заявка, неисправность, статус, фото и комментарии.
- `repairRequests/{requestId}/history/{historyId}` — история смены статусов.

## Статусы заявки
`NEW` → `ACCEPTED` → `PARTS_ORDERED` → `READY_FOR_REPAIR` → `IN_REPAIR` → `COMPLETED`; также предусмотрен `REJECTED`.

## Важно
Это стартовый каркас, а не готовый к эксплуатации релиз. Экран заявки пока демонстрационный; далее подключаются реальная авторизация, загрузка/просмотр заявок, управление автомобилями и пользователями, фото, история и push-уведомления. Перед запуском на реальных данных нужно протестировать Firestore/Storage Rules и серверные функции.
