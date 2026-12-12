import 'dart:math' as math;

import 'package:flutter/animation.dart';

/// A normalized under-damped spring curve matching Miuix's Folme motion.
/// It intentionally allows a small overshoot near the end of the animation.
class MiuixSpringCurve extends Curve {
  const MiuixSpringCurve({
    this.damping = 0.78,
    this.response = 0.42,
    this.durationSeconds = 0.42,
  }) : assert(damping > 0 && damping < 1),
       assert(response > 0),
       assert(durationSeconds > 0);

  final double damping;
  final double response;
  final double durationSeconds;

  double _position(double elapsed) {
    final omega = 2 * math.pi / response;
    final dampedOmega = omega * math.sqrt(1 - damping * damping);
    final decay = math.exp(-damping * omega * elapsed);
    final phase = dampedOmega * elapsed;
    return 1 - decay *
        (math.cos(phase) +
            damping / math.sqrt(1 - damping * damping) * math.sin(phase));
  }

  @override
  double transformInternal(double t) {
    if (t <= 0) return 0;
    if (t >= 1) return 1;
    final end = _position(durationSeconds);
    if (end == 0) return t;
    return _position(t * durationSeconds) / end;
  }
}
