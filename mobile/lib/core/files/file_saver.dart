import 'package:file_picker/file_picker.dart';
import 'package:flutter/foundation.dart';

/// Dosya kaydedici: ekranlar doğrudan file_picker'ı değil bunu kullanır, testler sahtesini verir.
/// Kaydedildiyse true, kullanıcı vazgeçtiyse false döner.
typedef FileSaver = Future<bool> Function({required String fileName, required List<int> bytes});

/// Android'de sistemin "Farklı kaydet" penceresini açar (kullanıcı İndirilenler gibi bir klasör seçer; depolama
/// izni gerekmez). Chrome önizlemesinde tarayıcı dosyayı indirir. Yalnızca PDF kaydedilir (CV).
Future<bool> savePdfWithFilePicker({required String fileName, required List<int> bytes}) async {
  final uri = await FilePicker.saveFile(
    fileName: fileName,
    bytes: Uint8List.fromList(bytes),
    mimeType: 'application/pdf',
    dialogTitle: 'CV’yi kaydet',
  );
  // Web'de dosya tarayıcı indirmesiyle kaydedilir ve eklenti her zaman null döner; vazgeçme yoktur
  return kIsWeb || uri != null;
}
