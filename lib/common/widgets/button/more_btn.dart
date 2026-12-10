import 'package:flutter_miuix/miuix.dart';
import 'package:material_ui/material_ui.dart';

Widget moreTextButton({
  String text = '查看更多',
  required VoidCallback onTap,
  EdgeInsets? padding,
  Color? color,
}) {
  return MiuixButton(
    onPressed: onTap,
    insideMargin:
        padding ?? const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
    child: Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(
          text,
          style: TextStyle(color: color, height: 1),
        ),
        Icon(
          Icons.keyboard_arrow_right,
          size: 22,
          color: color,
        ),
      ],
    ),
  );
}
