import 'package:flutter_miuix/miuix.dart';
import 'package:material_ui/material_ui.dart' show BuildContext, Widget, VoidCallback, Color, SizedBox;

Widget iconButton({
  BuildContext? context,
  String? tooltip,
  required Widget icon,
  required VoidCallback? onPressed,
  double size = 36,
  double? iconSize,
  Color? bgColor,
  Color? iconColor,
}) {
  Color? backgroundColor = bgColor;
  Color? foregroundColor = iconColor;
  if (context != null) {
    final colorScheme = ColorScheme.of(context);
    backgroundColor = colorScheme.secondaryContainer;
    foregroundColor = colorScheme.onSecondaryContainer;
  }
  return SizedBox(
    width: size,
    height: size,
    child: MiuixIconButton(
      onPressed: onPressed,
      backgroundColor: backgroundColor,
      cornerRadius: size / 2,
      minWidth: size,
      minHeight: size,
      child: IconTheme(
        data: IconThemeData(
          size: iconSize ?? size / 2,
          color: foregroundColor,
        ),
        child: icon,
      ),
    ),
  );
}
