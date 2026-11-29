---
name: receipt-scanner
description: Правила работы CameraX + ZXing QR ФНС + ML Kit OCR fallback, дедупликация по UNIQUE(fn, fd, fp), обязательный экран подтверждения «Черновик чека» с подсветкой неуверенных полей и заполнение line_items.
---

# Receipt Scanner (Centsort)

Файлы: `ui/scanner/` (ScannerScreen, ScannerViewModel, components/CameraPreview, components/QrAnalyzer, parser/FnsQrParser), `ui/receipt/draft/` (DraftReceiptScreen, DraftReceiptViewModel), `data/repository/ReceiptRepository.kt`, `data/local/entity/ReceiptEntity.kt`, `data/local/entity/LineItemEntity.kt`.

## QR-сканирование (ФНС)

1. **CameraX + ZXing:** `CameraPreview` + `QrAnalyzer` (ZXing `QRCodeReader`, `PlanarYUVLuminanceSource`).
   - `imageProxy.close()` — обязательно в `finally`.
   - `provider.unbindAll()` в `DisposableEffect.onDispose` — камера не должна оставаться привязанной после выхода с экрана.
   - `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` + single-thread executor.

2. **Парсинг QR ФНС** — `FnsQrParser.parse(qr)`:
   - Формат: `t=...&s=...&fn=...&i=...&fp=...&n=...` (время `yyyyMMdd'T'HHmm`, сумма в рублях с копейками).
   - Сумма: `BigDecimal(s).movePointRight(2).longValueExact()` → `Long` копеек. Никаких `Double`.
   - Валидация: `fn.length >= 10`, `fd`/`fp` непустые, `totalKopecks > 0`.
   - `operationType` (`n`): 1 = приход, 2 = возврат/расход — учитывать при создании транзакции.

3. **Дедупликация:** `ReceiptEntity` имеет `Index(value = ["fn", "fd", "fp"], unique = true)`. При повторном сканировании того же чека — не создавать дубликат, а открывать существующий черновик/чек.

## OCR fallback (ML Kit)

- Если QR не распознан или `FnsQrParser.parse` вернул `null` — предложить ручной ввод или OCR-фото чека (ML Kit Text Recognition).
- OCR-результат — только ПРЕДЛАРИТЕЛЬНЫЙ: все поля обязательны к подтверждению пользователем.

## Экран «Черновик чека» (DraftReceiptScreen)

Обязателен перед сохранением:

1. **Подсветка неуверенных полей** — поля, распознанные с низкой уверенностью (OCR) или отсутствующие в QR, визуально выделяются (цвет/иконка) и требуют подтверждения.
2. **Поля черновика:** дата покупки, сумма, продавец (`sellerName`/`sellerInn`), категория, список позиций (`line_items`).
3. **`line_items`** — каждая позиция: `name`, `quantity_x1000` (Long), `price_kopecks`, `total_kopecks`, `category_id`, `sort_order`. Сумма позиций должна сходиться с `total_kopecks` чека (допускается ручная корректировка).
4. **Категории** — пользователь назначает/подтверждает категорию для чека и каждой позиции; неуверенные совпадения подсвечиваются.
5. **Статус чека** — `ReceiptStatus` (DRAFT → CONFIRMED); транзакция создаётся только после подтверждения.
6. Все тексты — через `stringResource` (ru/en).

## Правила

- Транзакция из чека: `source = ReceiptSource` (QR/OCR/MANUAL), `receiptId` связывает с `ReceiptEntity`.
- `Transfer` никогда не создаётся из чека.
- Суммы — `Long` копейки, количество — `Long` x1000.
- Дата покупки — `purchaseAt` (epoch millis) → при создании транзакции конвертировать в `dateEpochDay`.
- `rawJson`/`rawQr` — сохранять исходные данные для отладки.
