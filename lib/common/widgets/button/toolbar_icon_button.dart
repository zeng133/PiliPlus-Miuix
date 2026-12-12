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
    const radius = BorderRadius.all(Radius.circular(18));
    return Tooltip(
      message: tooltip ?? '',
      child: SizedBox(
        width: 36,
        height: 36,
        child: MiuixPressable(
          onPressed: onPressed,
          feedbackType: MiuixPressFeedbackType.sink,
          sinkAmount: 0.94,
          borderRadius: radius,
          child: DecoratedBox(
            decoration: BoxDecoration(
              color: selected ? colorScheme.secondaryContainer : null,
              borderRadius: radius,
            ),
            child: Center(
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
        ),
      ),
    );
  }
}
