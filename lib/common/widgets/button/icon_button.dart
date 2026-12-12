import 'package:flutter_miuix/miuix.dart';
import 'package:material_ui/material_ui.dart';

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

  final radius = BorderRadius.circular(size / 2);
  return SizedBox(
    width: size,
    height: size,
    child: MiuixPressable(
      onPressed: onPressed,
      feedbackType: MiuixPressFeedbackType.sink,
      sinkAmount: 0.94,
      borderRadius: radius,
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: backgroundColor,
          borderRadius: radius,
        ),
        child: Center(
          child: IconTheme(
            data: IconThemeData(
              size: iconSize ?? size / 2,
              color: foregroundColor,
            ),
            child: icon,
          ),
        ),
      ),
    ),
  );
}
