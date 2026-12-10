import 'package:get/get.dart';
import 'package:flutter_miuix/miuix.dart';
import 'package:material_ui/material_ui.dart';

Future<bool> showConfirmDialog({
  required BuildContext context,
  required Widget title,
  Widget? content,
  // @Deprecated('use `bool result = await showConfirmDialog()` instead')
  VoidCallback? onConfirm,
}) async {
  return await showDialog<bool>(
        context: context,
        builder: (dialogContext) => Dialog(
          backgroundColor: Colors.transparent,
          surfaceTintColor: Colors.transparent,
          elevation: 0,
          insetPadding: const EdgeInsets.symmetric(horizontal: 28),
          child: MiuixCard(
            cornerRadius: 24,
            insideMargin: EdgeInsets.zero,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(24, 24, 24, 16),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  DefaultTextStyle(
                    style: Theme.of(dialogContext).textTheme.titleLarge!,
                    child: title,
                  ),
                  if (content != null) ...[
                    const SizedBox(height: 12),
                    DefaultTextStyle(
                      style: Theme.of(dialogContext).textTheme.bodyMedium!,
                      child: content,
                    ),
                  ],
                  const SizedBox(height: 24),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.end,
                    children: [
                      MiuixTextButton(
                        '取消',
                        onPressed: () => Get.back(result: false),
                      ),
                      const SizedBox(width: 8),
                      MiuixButton(
                        onPressed: () {
                          Get.back(result: true);
                          onConfirm?.call();
                        },
                        colors: MiuixButtonDefaults.buttonColorsPrimary(
                          dialogContext,
                        ),
                        child: const Text('确认'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ),
      ) ??
      false;
}

Widget _statusItem({
  required bool enabled,
  required String text,
  required VoidCallback onTap,
}) {
  return MiuixBasicComponent(
    title: '标记为 $text',
    enabled: enabled,
    onClick: enabled ? onTap : null,
    endActions: enabled
        ? null
        : const [Icon(Icons.check, size: 22)],
    insideMargin: const EdgeInsets.symmetric(horizontal: 18, vertical: 12),
  );
}

void showPgcFollowDialog({
  required BuildContext context,
  required String type,
  required int followStatus,
  required ValueChanged<int> onUpdateStatus,
}) {
  showDialog(
    context: context,
    builder: (context) => Dialog(
      backgroundColor: Colors.transparent,
      surfaceTintColor: Colors.transparent,
      elevation: 0,
      insetPadding: const EdgeInsets.symmetric(horizontal: 28),
      child: MiuixCard(
        cornerRadius: 24,
        insideMargin: const EdgeInsets.symmetric(vertical: 8),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ...const [
              (followStatus: 3, title: '看过'),
              (followStatus: 2, title: '在看'),
              (followStatus: 1, title: '想看'),
            ].map(
              (item) => _statusItem(
                enabled: followStatus != item.followStatus,
                text: item.title,
                onTap: () {
                  Get.back();
                  onUpdateStatus(item.followStatus);
                },
              ),
            ),
            MiuixBasicComponent(
              title: '取消$type',
              onClick: () {
                Get.back();
                onUpdateStatus(-1);
              },
              insideMargin: const EdgeInsets.symmetric(
                horizontal: 18,
                vertical: 12,
              ),
            ),
          ],
        ),
      ),
    ),
  );
}
