import 'package:file_picker/file_picker.dart';

import '../api/candidate_api.dart';

/// PDF seçici: ekranlar doğrudan file_picker'ı değil bunu kullanır, testler sahtesini verir.
/// Kullanıcı vazgeçerse null döner.
typedef PdfPicker = Future<PdfFile?> Function();

/// file_picker ile tek PDF seçer; baytlar hem Android'de hem web önizlemesinde aynı yoldan okunur.
Future<PdfFile?> pickPdfWithFilePicker() async {
  final file = await FilePicker.pickFile(type: FileType.custom, allowedExtensions: const ['pdf']);
  if (file == null) return null;
  return PdfFile(name: file.name, bytes: await file.readAsBytes());
}
