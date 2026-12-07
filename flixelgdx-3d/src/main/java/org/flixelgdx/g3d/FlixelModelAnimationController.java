/*
 * MIT License
 *
 * Copyright (c) 2026 stringdotjar
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package org.flixelgdx.g3d;

import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.signal.FlixelSignal;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Plays the animation clips of a loaded glTF model file on one model: the 3D counterpart of the 2D
 * {@code FlixelAnimationController}, reached through {@link FlixelModel#animation}.
 *
 * <p>The clips ({@link FlixelModelClip}) are like sheet music shared by every model of the same file; this controller
 * is the musician of one model, who decides which piece plays, where in it the model is, how fast it goes, and whether
 * it repeats. Two foxes of the same file can therefore run and sit at the same time.
 *
 * <pre>{@code
 * FlixelModel fox = new FlixelModel().loadModel(Flixel.files.internal("models/fox.glb"));
 * fox.animation.play("Walk");               // Loops by default.
 * fox.animation.play("Run", 0.3f);          // Blends from the walk into a run over 0.3 seconds.
 * fox.animation.play("Survey", false);      // Plays once and holds its last pose.
 * fox.animation.onAnimationFinished.add(clip -> fox.animation.play("Walk", 0.2f));
 * fox.animation.setSpeed(0.5f);             // Slow motion.
 * }</pre>
 *
 * <h2>How a pose is made</h2>
 *
 * <p>The model's {@link FlixelModel#update(float)} moves the clock and samples the clip: every node the clip animates
 * starts from the transform the file gives it (its rest pose), the clip's channels write the parts they animate, and
 * the result is set on the model's {@link FlixelModelNode}s, whose dirty flags rebuild their world matrices only when
 * the model is drawn. Only the parts (translation, rotation, scale and morph target weights) that the playing clips
 * animate are set, so a node the clips leave alone keeps whatever transform the game gives it. Nothing is allocated
 * while playing: the pose arrays are created once when the file is loaded.
 *
 * <h2>Crossfades</h2>
 *
 * <p>{@link #play(String, float)} blends from the clip that was playing into the new one: during the fade both clips
 * keep playing, and every animated part is mixed from the old clip's value to the new clip's value by how far the fade
 * is (translations, scales and weights straight, rotations along the shortest arc). A part only one of the two clips
 * animates is mixed with the rest pose. A new crossfade that starts while another one runs drops the oldest clip right
 * away, which can make it jump; start the next fade when the last one ended ({@link #isFading()}) for the smoothest
 * result.
 */
public final class FlixelModelAnimationController {

  private static final float[] NO_FLOATS = {};
  private static final int[] NO_INTS = {};
  private static final int MASK_TRANSLATION = 1 << FlixelModelClip.PATH_TRANSLATION;
  private static final int MASK_ROTATION = 1 << FlixelModelClip.PATH_ROTATION;
  private static final int MASK_SCALE = 1 << FlixelModelClip.PATH_SCALE;
  private static final int MASK_WEIGHTS = 1 << FlixelModelClip.PATH_WEIGHTS;

  /**
   * Dispatched once when a clip that does not loop reaches its end (or its start, when it plays backward). The clip
   * that finished is passed along.
   */
  @NotNull
  public final FlixelSignal<FlixelModelClip> onAnimationFinished = new FlixelSignal<>();

  private final FlixelModel model;
  private final FlixelQuaternion rotation = new FlixelQuaternion();
  @Nullable
  private FlixelModelData data;
  @Nullable
  private FlixelModelClip current;
  @Nullable
  private FlixelModelClip previous;
  private float[] pose = NO_FLOATS;
  private float[] fromPose = NO_FLOATS;
  private float[] weights = NO_FLOATS;
  private float[] fromWeights = NO_FLOATS;
  // For every node, which parts (one bit per FlixelModelClip path) the playing clips animate.
  private int[] masks = NO_INTS;
  private float time;
  private float previousTime;
  private float speed = 1f;
  private float fadeTime;
  private float fadeDuration;

  private boolean looping = true;
  private boolean previousLooping;
  private boolean paused;
  private boolean finished;

  /**
   * Creates the controller of a model. Every {@link FlixelModel} creates its own.
   *
   * @param model The model whose nodes the clips move.
   */
  FlixelModelAnimationController(@NotNull FlixelModel model) {
    this.model = model;
  }

  /**
   * Plays the clip with the given name from its start, looping.
   *
   * @param name The clip's name in the file.
   * @return {@code true} when the file has a clip with that name; otherwise nothing changes.
   */
  public boolean play(@NotNull String name) {
    return play(name, true, true);
  }

  /**
   * Plays the clip at an index of the file from its start, looping.
   *
   * @param index The clip index, from 0 to {@link #getClipCount()} minus 1.
   * @return {@code true}, for symmetry with {@link #play(String)}.
   * @throws IllegalArgumentException If no file is loaded or the file has no clip at that index.
   */
  public boolean play(int index) {
    return play(index, true, 0f);
  }

  /**
   * Plays the clip with the given name from its start.
   *
   * @param name The clip's name in the file.
   * @param loop {@code true} to start over at the end, {@code false} to stop and hold the last pose.
   * @return {@code true} when the file has a clip with that name; otherwise nothing changes.
   */
  public boolean play(@NotNull String name, boolean loop) {
    return play(name, loop, true);
  }

  /**
   * Blends from the playing clip into the clip with the given name, looping (see the class description).
   *
   * <p>When that clip is already playing and has not finished, it simply keeps playing, so this can be called every
   * frame, for example with the clip that matches how fast a character moves.
   *
   * <pre>{@code
   * hero.animation.play(speed > 4f ? "Run" : "Walk", 0.25f);
   * }</pre>
   *
   * @param name The clip's name in the file.
   * @param fadeSeconds How long the blend takes, in seconds. 0, or nothing playing, switches at once.
   * @return {@code true} when the file has a clip with that name; otherwise nothing changes.
   * @throws IllegalArgumentException If {@code fadeSeconds} is negative or not a finite number.
   */
  public boolean play(@NotNull String name, float fadeSeconds) {
    return play(name, true, fadeSeconds);
  }

  /**
   * Plays the clip at an index of the file from its start.
   *
   * @param index The clip index, from 0 to {@link #getClipCount()} minus 1.
   * @param loop {@code true} to start over at the end, {@code false} to stop and hold the last pose.
   * @return {@code true}, for symmetry with {@link #play(String, boolean)}.
   * @throws IllegalArgumentException If no file is loaded or the file has no clip at that index.
   */
  public boolean play(int index, boolean loop) {
    return play(index, loop, 0f);
  }

  /**
   * Plays the clip with the given name.
   *
   * @param name The clip's name in the file.
   * @param loop {@code true} to start over at the end, {@code false} to stop and hold the last pose.
   * @param forceRestart {@code false} to let the clip keep playing when it already plays and has not finished, like
   *     the 2D controller.
   * @return {@code true} when the file has a clip with that name; otherwise nothing changes.
   */
  public boolean play(@NotNull String name, boolean loop, boolean forceRestart) {
    FlixelModelClip clip = find(name);
    if (clip == null) {
      return false;
    }
    start(clip, loop, forceRestart, 0f);
    return true;
  }

  /**
   * Blends from the playing clip into the clip with the given name, like {@link #play(String, float)}.
   *
   * @param name The clip's name in the file.
   * @param loop {@code true} to start over at the end, {@code false} to stop and hold the last pose.
   * @param fadeSeconds How long the blend takes, in seconds. 0, or nothing playing, switches at once.
   * @return {@code true} when the file has a clip with that name; otherwise nothing changes.
   * @throws IllegalArgumentException If {@code fadeSeconds} is negative or not a finite number.
   */
  public boolean play(@NotNull String name, boolean loop, float fadeSeconds) {
    checkFade(fadeSeconds);
    FlixelModelClip clip = find(name);
    if (clip == null) {
      return false;
    }
    start(clip, loop, false, fadeSeconds);
    return true;
  }

  /**
   * Blends from the playing clip into the clip at an index of the file, like {@link #play(String, float)}. With a
   * fade of 0 the clip always starts over.
   *
   * @param index The clip index, from 0 to {@link #getClipCount()} minus 1.
   * @param loop {@code true} to start over at the end, {@code false} to stop and hold the last pose.
   * @param fadeSeconds How long the blend takes, in seconds. 0, or nothing playing, switches at once.
   * @return {@code true}, for symmetry with {@link #play(String, boolean, float)}.
   * @throws IllegalArgumentException If no file is loaded, the file has no clip at that index, or {@code fadeSeconds}
   *     is negative or not a finite number.
   */
  public boolean play(int index, boolean loop, float fadeSeconds) {
    checkFade(fadeSeconds);
    FlixelModelData shown = data;
    if (shown == null || index < 0 || index >= shown.getClipCount()) {
      throw new IllegalArgumentException("The model has " + getClipCount() + " animation clips, so " + index
          + " is not one of them.");
    }
    start(shown.getClip(index), loop, fadeSeconds <= 0f, fadeSeconds);
    return true;
  }

  /** Stops playing. The nodes keep the pose they have, and the game may move them freely again. */
  public void stop() {
    current = null;
    previous = null;
    finished = false;
    clearMasks();
  }

  /** Pauses the clock, so the model holds its pose until {@link #resume()} is called. */
  public void pause() {
    paused = true;
  }

  /** Lets the clock run again after {@link #pause()}. */
  public void resume() {
    paused = false;
  }

  /**
   * Moves the clock and poses the model. {@link FlixelModel#update(float)} calls this; call it yourself only for a
   * model that is not updated by a scene.
   *
   * <p>A looping clip starts over when it passes its end. A clip that does not loop stops at its end, holds its last
   * pose and dispatches {@link #onAnimationFinished} once. Nothing is allocated.
   *
   * @param elapsed Seconds elapsed since the last update.
   */
  public void update(float elapsed) {
    FlixelModelClip playing = current;
    if (playing == null || paused) {
      return;
    }
    float step = elapsed * speed;
    time = advance(time, step, playing.getDuration(), looping);
    if (previous != null) {
      previousTime = advance(previousTime, step, previous.getDuration(), previousLooping);
      fadeTime += elapsed;
      if (fadeTime >= fadeDuration) {
        previous = null;
        updateMasks();
      }
    }
    apply();
    boolean done = !looping && (speed >= 0f ? time >= playing.getDuration() : time <= 0f);
    if (done && !finished) {
      finished = true;
      onAnimationFinished.dispatch(playing);
    }
  }

  /**
   * Called by the model when it loads a file: makes room for the poses of its nodes and stops playing.
   *
   * @param loaded The model's new data.
   */
  @SuppressWarnings("jlint:hot-path-allocation")
  void attach(@NotNull FlixelModelData loaded) {
    data = loaded;
    int nodes = loaded.getNodeCount();
    pose = new float[nodes * FlixelModelClip.POSE_FLOATS];
    fromPose = new float[pose.length];
    weights = new float[loaded.getRestWeights().length];
    fromWeights = new float[weights.length];
    masks = new int[nodes];
    stop();
  }

  /** Called by the model when it lets go of its file: stops playing and forgets the poses. */
  void detach() {
    stop();
    data = null;
    pose = NO_FLOATS;
    fromPose = NO_FLOATS;
    weights = NO_FLOATS;
    fromWeights = NO_FLOATS;
    masks = NO_INTS;
  }

  @Nullable
  private FlixelModelClip find(String name) {
    Objects.requireNonNull(name, "The clip name cannot be null.");
    FlixelModelData shown = data;
    int index = shown != null ? shown.findClip(name) : -1;
    return index >= 0 ? shown.getClip(index) : null;
  }

  private void start(FlixelModelClip clip, boolean loop, boolean forceRestart, float fadeSeconds) {
    if (clip == current && !forceRestart && !isFinished()) {
      looping = loop;
      return;
    }
    if (fadeSeconds > 0f && current != null && current != clip) {
      previous = current;
      previousTime = time;
      previousLooping = looping;
      fadeTime = 0f;
      fadeDuration = fadeSeconds;
    } else {
      previous = null;
    }
    current = clip;
    looping = loop;
    time = speed < 0f ? clip.getDuration() : 0f;
    finished = false;
    updateMasks();
    // The first pose shows right away, so the model never shows the old clip for a frame.
    apply();
  }

  private static void checkFade(float fadeSeconds) {
    if (!(fadeSeconds >= 0f) || Float.isInfinite(fadeSeconds)) {
      throw new IllegalArgumentException("A fade must last 0 seconds or more, but it was " + fadeSeconds + ".");
    }
  }

  // Moves a clip's clock, wrapping it around a looping clip and stopping it at either end of one that does not loop.
  private static float advance(float clock, float step, float duration, boolean loop) {
    float next = clock + step;
    if (!(duration > 0f)) {
      return 0f;
    }
    if (loop) {
      next %= duration;
      return next < 0f ? next + duration : next;
    }
    return Math.max(0f, Math.min(duration, next));
  }

  private void clearMasks() {
    int[] all = masks;
    for (int i = 0; i < all.length; i++) {
      all[i] = 0;
    }
  }

  // Remembers which parts of which nodes the playing clips animate.
  private void updateMasks() {
    clearMasks();
    markChannels(current);
    markChannels(previous);
  }

  private void markChannels(@Nullable FlixelModelClip clip) {
    if (clip == null) {
      return;
    }
    for (int c = 0, n = clip.getChannelCount(); c < n; c++) {
      masks[clip.getChannelNode(c)] |= 1 << clip.getChannelPath(c);
    }
  }

  // Samples the playing clips (blended during a crossfade) and sets the parts they animate on the model's nodes.
  private void apply() {
    FlixelModelData shown = data;
    FlixelModelClip playing = current;
    if (shown == null || playing == null) {
      return;
    }
    float[] rest = shown.getRestPose();
    float[] restWeights = shown.getRestWeights();
    int[] starts = shown.getMorphWeightStarts();
    System.arraycopy(rest, 0, pose, 0, pose.length);
    System.arraycopy(restWeights, 0, weights, 0, weights.length);
    playing.sample(time, pose, weights, starts);
    FlixelModelClip old = previous;
    if (old != null) {
      System.arraycopy(rest, 0, fromPose, 0, fromPose.length);
      System.arraycopy(restWeights, 0, fromWeights, 0, fromWeights.length);
      old.sample(previousTime, fromPose, fromWeights, starts);
      blend(getFadeWeight(), starts);
    }
    int[] all = masks;
    for (int i = 0; i < all.length; i++) {
      int mask = all[i];
      if (mask == 0) {
        continue;
      }
      FlixelModelNode node = model.getNode(i);
      int at = i * FlixelModelClip.POSE_FLOATS;
      float[] p = pose;
      if ((mask & MASK_TRANSLATION) != 0) {
        node.setPosition(p[at], p[at + 1], p[at + 2]);
      }
      if ((mask & MASK_ROTATION) != 0) {
        node.setRotation(rotation.set(p[at + 3], p[at + 4], p[at + 5], p[at + 6]));
      }
      if ((mask & MASK_SCALE) != 0) {
        node.setScale(p[at + 7], p[at + 8], p[at + 9]);
      }
      if ((mask & MASK_WEIGHTS) != 0) {
        node.setMorphWeights(weights, starts[i]);
      }
    }
  }

  // Mixes the old clip's pose (fromPose) into the new clip's pose by how far the crossfade is.
  private void blend(float amount, int[] starts) {
    int[] all = masks;
    float[] to = pose;
    float[] from = fromPose;
    for (int i = 0; i < all.length; i++) {
      int mask = all[i];
      if (mask == 0) {
        continue;
      }
      int at = i * FlixelModelClip.POSE_FLOATS;
      for (int k = 0; k < 3; k++) {
        to[at + k] = from[at + k] + (to[at + k] - from[at + k]) * amount;
        to[at + 7 + k] = from[at + 7 + k] + (to[at + 7 + k] - from[at + 7 + k]) * amount;
      }
      FlixelModelClip.slerp(from, at + 3, to, at + 3, amount, to, at + 3);
      if ((mask & MASK_WEIGHTS) != 0) {
        int count = model.getNode(i).getMorphWeightCount();
        for (int w = starts[i], end = w + count; w < end; w++) {
          weights[w] = fromWeights[w] + (weights[w] - fromWeights[w]) * amount;
        }
      }
    }
  }

  /**
   * Moves the clock of the playing clip to a time and poses the model right away, even while paused.
   *
   * @param seconds The time from the clip's start. A looping clip wraps it into its length, and one that does not loop
   *     keeps it between 0 and its length.
   * @throws IllegalArgumentException If {@code seconds} is not a finite number.
   */
  public void setTime(float seconds) {
    if (Float.isNaN(seconds) || Float.isInfinite(seconds)) {
      throw new IllegalArgumentException("The time must be a finite number, but it was " + seconds + ".");
    }
    FlixelModelClip playing = current;
    if (playing == null) {
      return;
    }
    time = advance(0f, seconds, playing.getDuration(), looping);
    finished = false;
    apply();
  }

  /**
   * Sets how fast the clips play.
   *
   * @param speed 1 for the speed the file was made at, 2 for twice as fast, 0 to stand still, and a negative value to
   *     play backward (a clip started while the speed is negative starts at its end).
   * @throws IllegalArgumentException If {@code speed} is not a finite number.
   */
  public void setSpeed(float speed) {
    if (Float.isNaN(speed) || Float.isInfinite(speed)) {
      throw new IllegalArgumentException("The speed must be a finite number, but it was " + speed + ".");
    }
    this.speed = speed;
  }

  /**
   * Returns whether the playing clip does not loop and reached its end (its start, when playing backward).
   *
   * @return {@code true} when a clip that does not loop finished, or when nothing plays.
   */
  public boolean isFinished() {
    FlixelModelClip playing = current;
    if (playing == null) {
      return true;
    }
    return !looping && (speed >= 0f ? time >= playing.getDuration() : time <= 0f);
  }

  /**
   * Returns whether a crossfade is mixing two clips right now.
   *
   * @return {@code true} while the clip that played before is still being blended out.
   */
  public boolean isFading() {
    return previous != null;
  }

  /**
   * Returns how far the crossfade is.
   *
   * @return 0 at the start of a fade, 1 at its end, and 1 when no fade runs.
   */
  public float getFadeWeight() {
    return previous == null || !(fadeDuration > 0f) ? 1f : Math.min(1f, fadeTime / fadeDuration);
  }

  /**
   * Returns the name of the playing clip, like the 2D controller.
   *
   * @return The name, or an empty string when nothing plays or the clip has no name.
   */
  public @NotNull String getCurrentAnim() {
    FlixelModelClip playing = current;
    String name = playing != null ? playing.getName() : null;
    return name != null ? name : "";
  }

  /**
   * Returns the number of clips the model can play.
   *
   * @return The clip count of the loaded file, or 0 when no file is loaded.
   */
  public int getClipCount() {
    FlixelModelData shown = data;
    return shown != null ? shown.getClipCount() : 0;
  }

  /**
   * Returns the playing clip.
   *
   * @return The clip, or {@code null} when nothing plays.
   */
  public @Nullable FlixelModelClip getCurrent() {
    return current;
  }

  /**
   * Returns the time of the playing clip.
   *
   * @return Seconds from the clip's start.
   */
  public float getTime() {
    return time;
  }

  public float getSpeed() {
    return speed;
  }

  /**
   * Returns whether the playing clip starts over at its end.
   *
   * @return {@code true} for a looping clip.
   */
  public boolean isLooping() {
    return looping;
  }

  public boolean isPaused() {
    return paused;
  }
}
