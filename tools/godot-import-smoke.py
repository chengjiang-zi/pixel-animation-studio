"""Load the four-frame integration-test export in a disposable Godot project."""
import argparse
import os
import pathlib
import subprocess
import tempfile
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("zip", type=pathlib.Path)
parser.add_argument("--godot", default="godot")
args = parser.parse_args()
with tempfile.TemporaryDirectory(prefix="pixel-godot-") as tmp:
    project = pathlib.Path(tmp)
    asset = project / "nested" / "sprite"
    asset.mkdir(parents=True)
    with zipfile.ZipFile(args.zip) as source:
        assert set(source.namelist()) == {"sheet.png", "sprite_frames.tres"}
        for name in ("sheet.png", "sprite_frames.tres"):
            (asset / name).write_bytes(source.read(name))
    (project / "project.godot").write_text('config_version=5\n[application]\nconfig/name="Pixel import test"\n[rendering]\nrenderer/rendering_method="gl_compatibility"\n')
    (project / "verify.gd").write_text('''extends SceneTree
func _initialize() -> void:
    var frames := load("res://nested/sprite/sprite_frames.tres") as SpriteFrames
    if frames == null or frames.get_frame_count(&"animation") != 4:
        quit(1)
        return
    var expected := [80.0, 160.0, 100.0, 60.0]
    var total := 0.0
    for i in range(4):
        var texture := frames.get_frame_texture(&"animation", i) as AtlasTexture
        var ms := frames.get_frame_duration(&"animation", i) / frames.get_animation_speed(&"animation") * 1000.0
        if not is_equal_approx(ms, expected[i]) or texture == null or texture.atlas == null or texture.region != Rect2(i * 2, 0, 2, 2):
            quit(2)
            return
        total += ms
    if not is_equal_approx(total, 400.0):
        quit(3)
        return
    print("PASS: SpriteFrames loads from nested folder; four atlas frames; 80/160/100/60 ms, total 400 ms")
    quit()
''')
    env = dict(os.environ, XDG_CACHE_HOME=str(project / "cache"), XDG_CONFIG_HOME=str(project / "config"), XDG_DATA_HOME=str(project / "data"))
    command = [args.godot, "--headless", "--path", str(project)]
    subprocess.run(command + ["--editor", "--import"], check=True, env=env, timeout=90)
    subprocess.run(command + ["--script", "res://verify.gd"], check=True, env=env, timeout=30)
