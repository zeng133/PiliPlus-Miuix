import 'package:flutter_miuix/miuix.dart';
import 'package:material_ui/material_ui.dart';

class ToolbarIconButton extends StatelessWidget {
  final VoidCallback? onPressed;
  final Icon icon;
  final bool selected;
  final String? tooltip;

  const ToolbarIconButton({
    super.key,
    this.onPressed,
    required this.icon,
    required this.selected,
    this.tooltip,
  });

  @override
  Widget build(BuildContext context) {
    final colorScheme = ColorScheme.of(context);
    return Tooltip(
      message: tooltip ?? '',
      child: SizedBox(
        width: 36,
        height: 36,
        child: MiuixIconButton(
        onPressed: onPressed,
        minWidth: 36,
        minHeight: 36,
        cornerRadius: 18,
        backgroundColor: selected ? colorScheme.secondaryContainer : null,
        child: IconTheme(
          data: IconThemeData(
            color: selected
                ? colorScheme.onSecondaryContainer
                : colorScheme.outline,
          ),
          child: icon,
        ),
        ),
      ),
    );
  }
}
