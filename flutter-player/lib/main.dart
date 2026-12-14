import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:media_kit/media_kit.dart';
import 'package:media_kit_video/media_kit_video.dart';

const MethodChannel _channel = MethodChannel('com.example.piliplus/player');
const String _desktopUserAgent =
    'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.2 Safari/605.1.15';
const String _bilibiliReferer = 'https://www.bilibili.com';

@pragma('vm:entry-point')
void main() {
  WidgetsFlutterBinding.ensureInitialized();
  MediaKit.ensureInitialized();
  runApp(const PiliPlusPlayerModule());
}

class PiliPlusPlayerModule extends StatelessWidget {
  const PiliPlusPlayerModule({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark(useMaterial3: false).copyWith(
        scaffoldBackgroundColor: Colors.black,
        splashFactory: NoSplash.splashFactory,
      ),
      home: const _PlayerSurface(),
    );
  }
}

class _PlayerSurface extends StatefulWidget {
  const _PlayerSurface();

  @override
  State<_PlayerSurface> createState() => _PlayerSurfaceState();
}

class _PlayerSurfaceState extends State<_PlayerSurface> {
  Player? _player;
  VideoController? _videoController;
  final List<StreamSubscription<dynamic>> _subscriptions = [];

  bool _ready = false;
  bool _playing = false;
  bool _buffering = false;
  bool _controlsVisible = true;
  bool _logEnabled = false;
  bool _playerCreatedWithLog = false;
  bool _retrying = false;
  double _speed = 1.0;
  Duration _position = Duration.zero;
  Duration _duration = Duration.zero;
  String _title = '视频播放';
  String _owner = '';
  String _qualityLabel = '画质';
  String _audioLabel = '音轨';
  String _error = '';
  List<String> _videoUrls = const [];
  List<String> _audioUrls = const [];
  List<Map<String, dynamic>> _qualities = const [];
  List<Map<String, dynamic>> _audios = const [];
  List<Map<String, dynamic>> _parts = const [];
  int _videoIndex = 0;
  int _audioIndex = 0;
  int _selectedCid = 0;
  int _partIndex = 0;
  int _partCount = 1;
  int _attemptId = 0;
  double _lastDoubleTapX = 0;
  Timer? _hideTimer;

  @override
  void initState() {
    super.initState();
    _channel.setMethodCallHandler(_handleHostCall);
    _channel.invokeMethod<void>('ready');
  }

  Future<void> _ensurePlayer({required bool logEnabled}) async {
    if (_player != null && _playerCreatedWithLog != logEnabled) {
      await _disposePlayer();
    }
    if (_player != null) {
      _logEnabled = logEnabled;
      return;
    }
    _logEnabled = logEnabled;
    _playerCreatedWithLog = logEnabled;
    final player = await Player.create(
      configuration: PlayerConfiguration(
        logLevel: logEnabled ? MPVLogLevel.info : MPVLogLevel.error,
        options: const {
          'network-timeout': '30',
          'tls-verify': 'yes',
          'audio-set-media-role': 'yes',
        },
      ),
    );
    final controller = await VideoController.create(
      player,
      configuration: const VideoControllerConfiguration(
        enableHardwareAcceleration: true,
        androidAttachSurfaceAfterVideoParameters: false,
        hwdec: 'auto-safe',
      ),
    );
    player.setMediaHeader(
      userAgent: _desktopUserAgent,
      referer: _bilibiliReferer,
    );

    _player = player;
    _videoController = controller;
    _subscriptions.addAll([
      player.stream.playing.listen((value) {
        if (!mounted) return;
        setState(() {
          _playing = value;
          if (value) _buffering = false;
        });
        _scheduleHide();
      }),
      player.stream.buffering.listen((value) {
        if (!mounted) return;
        setState(() => _buffering = value);
      }),
      player.stream.position.listen((value) {
        if (!mounted) return;
        setState(() => _position = value);
      }),
      player.stream.duration.listen((value) {
        if (!mounted) return;
        setState(() => _duration = value);
      }),
      player.stream.log.listen((entry) {
        if (_logEnabled) {
          _sendHostLog(entry.level, '${entry.prefix}: ${_redact(entry.text)}');
        }
      }),
      player.stream.error.listen((message) {
        _onPlaybackError(message);
      }),
    ]);
  }

  Future<dynamic> _handleHostCall(MethodCall call) async {
    switch (call.method) {
      case 'setSource':
        final args = Map<String, dynamic>.from(call.arguments as Map);
        await _setSource(args);
        return true;
      case 'play':
        await _player?.play();
        return true;
      case 'pause':
        await _player?.pause();
        return true;
      case 'toggle':
        if (_playing) {
          await _player?.pause();
        } else {
          await _player?.play();
        }
        return true;
      case 'seek':
        final milliseconds = (call.arguments as num?)?.toInt() ?? 0;
        await _player?.seek(Duration(milliseconds: milliseconds));
        return true;
      case 'speed':
        final speed = (call.arguments as num?)?.toDouble() ?? 1.0;
        _speed = speed.clamp(0.25, 4.0);
        await _player?.setRate(_speed);
        if (mounted) setState(() {});
        return true;
      case 'stop':
        await _player?.pause();
        return true;
      case 'setLogEnabled':
        _logEnabled = (call.arguments as Map?)?['enabled'] == true;
        return true;
      default:
        throw PlatformException(
          code: 'not-implemented',
          message: 'Unknown player command: ${call.method}',
        );
    }
  }

  Future<void> _setSource(Map<String, dynamic> args) async {
    final logEnabled = args['logEnabled'] == true;
    await _ensurePlayer(logEnabled: logEnabled);
    _attemptId++;
    _videoIndex = 0;
    _audioIndex = 0;
    _videoUrls = _stringList(args['videoUrls']);
    _audioUrls = _stringList(args['audioUrls']);
    _qualities = _mapList(args['qualities']);
    _audios = _mapList(args['audios']);
    _parts = _mapList(args['parts']);
    _title = (args['title'] ?? '视频播放').toString();
    _owner = (args['owner'] ?? '').toString();
    _qualityLabel = (args['qualityLabel'] ?? '画质').toString();
    _audioLabel = (args['audioLabel'] ?? '音轨').toString();
    _selectedCid = (args['cid'] as num?)?.toInt() ?? 0;
    _partIndex = (args['partIndex'] as num?)?.toInt() ?? 0;
    _partCount = (args['partCount'] as num?)?.toInt() ?? 1;
    _error = '';
    _retrying = false;
    _position = Duration.zero;
    _duration = Duration.zero;
    _buffering = true;
    _controlsVisible = true;
    if (mounted) setState(() {});
    await _openCurrentSource(_attemptId);
  }

  Future<void> _openCurrentSource(int request) async {
    final player = _player;
    if (player == null || _videoUrls.isEmpty || request != _attemptId) {
      if (_videoUrls.isEmpty && mounted) {
        setState(() {
          _buffering = false;
          _error = '没有可用的视频地址';
        });
      }
      return;
    }
    final video = _videoUrls[_videoIndex];
    final audio = _audioUrls.isEmpty ? null : _audioUrls[_audioIndex];
    final source = _buildOriginalPlPlayerEdl(video, audio);
    _retrying = false;
    if (mounted) {
      setState(() {
        _buffering = true;
        _error = '';
      });
    }
    _sendHostLog('info', '开始播放：视频线路 ${_videoIndex + 1}/${_videoUrls.length}，音频线路 ${audio == null ? 0 : _audioIndex + 1}/${_audioUrls.length}');
    try {
      await player.open(
        Media(
          source,
          extras: const {
            'cache': 'yes',
            'demuxer-max-bytes': '67108864',
            'demuxer-max-back-bytes': '67108864',
          },
        ),
        play: true,
      );
      if (request == _attemptId && mounted) {
        setState(() {
          _buffering = false;
          _error = '';
        });
      }
      _scheduleHide();
    } catch (error, stack) {
      _sendHostLog('error', 'media_kit open 失败：${_redact(error.toString())}\n$stack');
      if (request == _attemptId) {
        await _tryNextSource(request, error.toString());
      }
    }
  }

  String _buildOriginalPlPlayerEdl(String video, String? audio) {
    if (audio == null || audio.isEmpty) return video;
    // This is the same EDL stream layout used by PiliPlus PLPlayerController.
    return 'edl://!no_chapters;%${video.length}%$video;!new_stream;!no_chapters;%${audio.length}%$audio';
  }

  void _onPlaybackError(String message) {
    _sendHostLog('error', 'MPV: ${_redact(message)}');
    final request = _attemptId;
    if (_retrying || request == 0) return;
    _tryNextSource(request, message);
  }

  Future<void> _tryNextSource(int request, String reason) async {
    if (_retrying || request != _attemptId) return;
    final hasMoreVideo = _videoIndex + 1 < _videoUrls.length;
    final hasMoreAudio = _audioIndex + 1 < _audioUrls.length;
    if (!hasMoreVideo && !hasMoreAudio) {
      if (mounted) {
        setState(() {
          _buffering = false;
          _error = _redact(reason);
        });
      }
      return;
    }
    _retrying = true;
    if (hasMoreVideo) {
      _videoIndex++;
    } else {
      _videoIndex = 0;
      _audioIndex++;
    }
    _sendHostLog('warn', '当前媒体线路打开失败，切换备用地址');
    await Future<void>.delayed(const Duration(milliseconds: 250));
    if (request == _attemptId) {
      await _openCurrentSource(request);
    }
  }

  void _sendHostLog(String level, String message) {
    if (!_logEnabled) return;
    _channel.invokeMethod<void>('log', {
      'level': level,
      'tag': 'FlutterPlayer',
      'message': _redact(message),
    });
  }

  Future<void> _sendEvent(String name, [Map<String, dynamic>? args]) async {
    await _channel.invokeMethod<void>('event', {
      'name': name,
      'args': args ?? <String, dynamic>{},
    });
  }

  void _scheduleHide() {
    _hideTimer?.cancel();
    if (!_playing) return;
    _hideTimer = Timer(const Duration(seconds: 4), () {
      if (mounted) setState(() => _controlsVisible = false);
    });
  }

  void _toggleControls() {
    setState(() => _controlsVisible = !_controlsVisible);
    if (_controlsVisible) _scheduleHide();
  }

  void _seekRelative(int seconds) {
    final target = _position + Duration(seconds: seconds);
    final upper = _duration == Duration.zero ? target : _duration;
    final safe = target < Duration.zero ? Duration.zero : (target > upper ? upper : target);
    _player?.seek(safe);
    setState(() {
      _position = safe;
      _controlsVisible = true;
    });
    _scheduleHide();
  }

  void _cycleSpeed() {
    const values = [0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0];
    final current = values.indexOf(_speed);
    _speed = values[(current + 1) % values.length];
    _player?.setRate(_speed);
    setState(() => _controlsVisible = true);
    _scheduleHide();
  }

  void _cycleAudio() {
    if (_audios.isEmpty) return;
    final next = (_audios.indexWhere((e) => e['label'] == _audioLabel) + 1) % _audios.length;
    final option = _audios[next];
    _sendEvent('audioChange', {'id': option['id']});
  }

  void _cycleQuality() {
    if (_qualities.isEmpty) return;
    final current = _qualities.indexWhere((e) => e['label'] == _qualityLabel);
    final next = (current + 1) % _qualities.length;
    final option = _qualities[next];
    _sendEvent('qualityChange', {'id': option['id']});
  }

  void _changePart(int delta) {
    if (_parts.isEmpty) return;
    final next = (_partIndex + delta).clamp(0, _parts.length - 1);
    if (next == _partIndex) return;
    _sendEvent('partChange', {'cid': _parts[next]['cid']});
  }

  String _format(Duration value) {
    final total = value.inSeconds;
    final hours = total ~/ 3600;
    final minutes = (total % 3600) ~/ 60;
    final seconds = total % 60;
    if (hours > 0) {
      return '${hours.toString().padLeft(2, '0')}:${minutes.toString().padLeft(2, '0')}:${seconds.toString().padLeft(2, '0')}';
    }
    return '${minutes.toString().padLeft(2, '0')}:${seconds.toString().padLeft(2, '0')}';
  }

  List<String> _stringList(dynamic value) =>
      value is List ? value.map((e) => e.toString()).where((e) => e.isNotEmpty).toList() : <String>[];

  List<Map<String, dynamic>> _mapList(dynamic value) {
    if (value is! List) return <Map<String, dynamic>>[];
    return value.whereType<Map>().map((e) => Map<String, dynamic>.from(e)).toList();
  }

  String _redact(String value) {
    return value
        .replaceAll(RegExp(r'https?://[^\s?]+\?[^\s]+'), '<媒体URL及签名已隐藏>')
        .replaceAll(RegExp(r'(?i)(cookie|authorization|access_key|token)=([^&\s]+)'), r'$1=<已隐藏>');
  }

  @override
  Widget build(BuildContext context) {
    final controller = _videoController;
    final positionValue = _duration.inMilliseconds <= 0
        ? 0.0
        : (_position.inMilliseconds / _duration.inMilliseconds).clamp(0.0, 1.0);
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: _toggleControls,
      onDoubleTapDown: (details) {
        _lastDoubleTapX = details.localPosition.dx;
      },
      onDoubleTap: () {
        final width = context.size?.width ?? 0;
        if (width > 0 && _lastDoubleTapX < width / 2) {
          _seekRelative(-10);
        } else {
          _seekRelative(10);
        }
      },
      child: ColoredBox(
        color: Colors.black,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (controller != null)
              Video(
                controller: controller,
                controls: NoVideoControls,
                fit: BoxFit.contain,
                fill: Colors.black,
                wakelock: true,
              )
            else
              const Center(child: CircularProgressIndicator(strokeWidth: 2)),
            if (_buffering)
              const Center(
                child: SizedBox(
                  width: 28,
                  height: 28,
                  child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                ),
              ),
            if (_error.isNotEmpty)
              Align(
                alignment: Alignment.center,
                child: Container(
                  constraints: const BoxConstraints(maxWidth: 330),
                  margin: const EdgeInsets.all(20),
                  padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.82),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Text(
                    _error,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: Colors.white, fontSize: 12),
                  ),
                ),
              ),
            if (_controlsVisible)
              Positioned.fill(
                child: DecoratedBox(
                  decoration: const BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [Color(0x99000000), Colors.transparent, Color(0xCC000000)],
                      stops: [0, 0.48, 1],
                    ),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            IconButton(
                              visualDensity: VisualDensity.compact,
                              padding: EdgeInsets.zero,
                              constraints: const BoxConstraints(minWidth: 34, minHeight: 34),
                              onPressed: () => _sendEvent('back'),
                              icon: const Icon(Icons.arrow_back, color: Colors.white, size: 24),
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(_title, maxLines: 1, overflow: TextOverflow.ellipsis,
                                      style: const TextStyle(color: Colors.white, fontSize: 13)),
                                  if (_owner.isNotEmpty)
                                    Text(_owner, maxLines: 1, overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(color: Color(0xCCFFFFFF), fontSize: 11)),
                                ],
                              ),
                            ),
                            Text('P ${_partIndex + 1}/$_partCount',
                                style: const TextStyle(color: Colors.white, fontSize: 12)),
                          ],
                        ),
                        const Spacer(),
                        Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            SliderTheme(
                              data: SliderTheme.of(context).copyWith(
                                trackHeight: 2.5,
                                thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 5),
                                overlayShape: const RoundSliderOverlayShape(overlayRadius: 10),
                                activeTrackColor: const Color(0xFF00A1D6),
                                inactiveTrackColor: const Color(0x66FFFFFF),
                                thumbColor: const Color(0xFF00A1D6),
                              ),
                              child: Slider(
                                min: 0,
                                max: _duration.inMilliseconds > 0 ? _duration.inMilliseconds.toDouble() : 1,
                                value: _position.inMilliseconds.clamp(0, _duration.inMilliseconds > 0 ? _duration.inMilliseconds : 1).toDouble(),
                                onChanged: (value) {
                                  final target = Duration(milliseconds: value.toInt());
                                  _player?.seek(target);
                                  setState(() => _position = target);
                                },
                              ),
                            ),
                            Row(
                              children: [
                                IconButton(
                                  visualDensity: VisualDensity.compact,
                                  padding: EdgeInsets.zero,
                                  constraints: const BoxConstraints(minWidth: 30, minHeight: 30),
                                  onPressed: () {
                                    if (_playing) {
                                      _player?.pause();
                                    } else {
                                      _player?.play();
                                    }
                                  },
                                  icon: Icon(_playing ? Icons.pause : Icons.play_arrow,
                                      color: Colors.white, size: 25),
                                ),
                                Text('${_format(_position)} / ${_format(_duration)}',
                                    style: const TextStyle(color: Colors.white, fontSize: 11)),
                                const Spacer(),
                                _chip('上一P', onPressed: () => _changePart(-1), enabled: _partIndex > 0),
                                _chip('下一P', onPressed: () => _changePart(1), enabled: _partIndex + 1 < _partCount),
                                _chip(_qualityLabel, onPressed: _cycleQuality, enabled: _qualities.isNotEmpty),
                                _chip(_audioLabel, onPressed: _cycleAudio, enabled: _audios.isNotEmpty),
                                _chip('${_speed.toStringAsFixed(2).replaceFirst(RegExp(r'0+$'), '').replaceFirst(RegExp(r'\.$'), '')}×',
                                    onPressed: _cycleSpeed),
                              ],
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _chip(String label, {required VoidCallback onPressed, bool enabled = true}) {
    return Padding(
      padding: const EdgeInsets.only(left: 3),
      child: TextButton(
        style: TextButton.styleFrom(
          foregroundColor: Colors.white,
          minimumSize: const Size(0, 28),
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
          backgroundColor: const Color(0x66000000),
          disabledForegroundColor: const Color(0x77FFFFFF),
        ),
        onPressed: enabled ? onPressed : null,
        child: Text(label, maxLines: 1, style: const TextStyle(fontSize: 10)),
      ),
    );
  }

  Future<void> _disposePlayer() async {
    for (final subscription in _subscriptions) {
      await subscription.cancel();
    }
    _subscriptions.clear();
    final player = _player;
    _player = null;
    _videoController = null;
    if (player != null) await player.dispose();
  }

  @override
  void dispose() {
    _hideTimer?.cancel();
    _channel.setMethodCallHandler(null);
    for (final subscription in _subscriptions) {
      subscription.cancel();
    }
    _subscriptions.clear();
    _player?.dispose();
    _player = null;
    _videoController = null;
    super.dispose();
  }
}
