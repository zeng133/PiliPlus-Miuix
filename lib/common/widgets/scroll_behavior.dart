import 'dart:io' show Platform;

import 'package:flutter/gestures.dart' show PointerDeviceKind;
import 'package:flutter_miuix/miuix.dart' show folmeSpring;
import 'package:material_ui/material_ui.dart';

const Set<PointerDeviceKind> desktopDragDevices = {
  .touch,
  .mouse,
  .trackpad,
  .stylus,
  .invertedStylus,
  .unknown,
};

class CustomScrollBehavior extends MaterialScrollBehavior {
  const CustomScrollBehavior();

  @override
  ScrollPhysics getScrollPhysics(BuildContext context) {
    if (Platform.isAndroid) return const MiuixScrollPhysics();
    return super.getScrollPhysics(context);
  }

  @override
  Widget buildScrollbar(
    BuildContext context,
    Widget child,
    ScrollableDetails details,
  ) => child;

  @override
  Widget buildOverscrollIndicator(
    BuildContext context,
    Widget child,
    ScrollableDetails details,
  ) => child;

  @override
  Set<PointerDeviceKind> get dragDevices => desktopDragDevices;
}

/// Android edge rebound using the Folme spring model used by Miuix motion.
class MiuixScrollPhysics extends BouncingScrollPhysics {
  const MiuixScrollPhysics({super.parent});

  @override
  SpringDescription get spring => folmeSpring(
    damping: 0.85,
    response: 0.42,
  );

  @override
  MiuixScrollPhysics applyTo(ScrollPhysics? ancestor) {
    return MiuixScrollPhysics(parent: buildParent(ancestor));
  }
}

class NoOverscrollIndicator extends CustomScrollBehavior {
  const NoOverscrollIndicator();

  @override
  ScrollPhysics getScrollPhysics(BuildContext context) =>
      const ClampingScrollPhysics();

  @override
  Widget buildOverscrollIndicator(
    BuildContext context,
    Widget child,
    ScrollableDetails details,
  ) => child;
}
