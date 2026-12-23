# TT2TG · Сборка / Building

## Русский

[TT2TG](../README.md) · [English](#english)

На Windows нужны PowerShell 7 и JDK 21 в JAVA_HOME или локальной папке .tools/jdk-21*. При разработке использовался Microsoft OpenJDK 21.0.13. Скрипт загружает в .tools отсутствующие файлы Android 35, Google R8 8.7.18 и тестовую библиотеку org.json, проверяет SHA-256 и отдельно компилирует заглушки хоста. D8 получает только классы плагина. Результат — dist/TT2TG.mtp. APK, установленный Android SDK, Python и ключ подписи не нужны.

```powershell
./build.ps1 -Test
./build.ps1 -LiveTest
./checks/webm.ps1 -FFmpeg ffmpeg
```

Первая команда выполняет локальные тесты после загрузки зависимостей. Вторая дополнительно проверяет api.telegram.org без токена, скачивает и декодирует опубликованную иконку проекта с системными сетевыми настройками Windows. Третья проверяет сборку WebM с помощью настольного FFmpeg с libvpx. В архиве три файла в корне. Загрузчик допускает до 64 элементов, 64 КиБ для манифеста, 16 МиБ для DEX и 1 МиБ для иконки.

### Запросы к Telegram

| Сценарий | 0.3.5 | 0.4.0 | Экономия |
| --- | ---: | ---: | ---: |
| Создать из 42 | 167 | 44 | 123 |
| Создать из 51 | 203 | 55 | 148 |
| Добавить 42 | 169 | 90 | 79 |

Измерено в `checks/BatchCheck.java` на имитаторе с неизменными идентификаторами. Учтены загрузка, публикация и чтение состава. Проверка адреса добавляет по одному запросу при создании в обеих версиях. Повторные запросы и проверка изменившихся файлов зависят от ответов Telegram.

## English

[TT2TG](../README.en.md) · [Русский](#русский)

Use PowerShell 7 on Windows and JDK 21 via JAVA_HOME or a local .tools/jdk-21* directory. Development used Microsoft OpenJDK 21.0.13. The build downloads missing Android 35 stubs, Google R8 8.7.18 and optional test-only org.json into .tools, then checks SHA-256. It compiles host headers separately, invokes D8 only on plugin classes and writes dist/TT2TG.mtp. No APK, SDK installation, Python or signing key is needed to rebuild.

```powershell
./build.ps1 -Test
./build.ps1 -LiveTest
./checks/webm.ps1 -FFmpeg ffmpeg
```

The first command runs offline tests after dependency setup. The optional second command also probes api.telegram.org without a token and downloads and decodes the published project icon using Windows network settings. The optional third command checks the Java WebM writer using desktop FFmpeg with libvpx. The ZIP contains three root entries. Host unpack limits are 64 entries, 64 KiB for manifest, 16 MiB for DEX and 1 MiB for icon.

### Telegram requests

| Scenario | 0.3.5 | 0.4.0 | Saved |
| --- | ---: | ---: | ---: |
| Create 42 | 167 | 44 | 123 |
| Create 51 | 203 | 55 | 148 |
| Append 42 | 169 | 90 | 79 |

Measured in `checks/BatchCheck.java` with a simulated API and unchanged IDs. Counts include uploads, writes and membership reads. Address lookup adds one request to both create paths. Retries and verification downloads vary with Telegram responses.
