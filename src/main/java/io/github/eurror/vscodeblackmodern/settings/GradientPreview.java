package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.util.ui.JBDimension;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.io.Serial;
import java.util.List;
import javax.swing.JPanel;

final class GradientPreview extends JPanel {
  @Serial private static final long serialVersionUID = 1L;
  private transient List<Color> stops =
      ChristmasGradientPresets.previewStops(ChristmasGradientPresets.DEFAULT);

  GradientPreview() {
    setPreferredSize(new JBDimension(160, 18));
    setOpaque(false);
  }

  void setPreset(String name) {
    stops = ChristmasGradientPresets.previewStops(name);
    repaint();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    super.paintComponent(graphics);
    if (getWidth() <= 0 || getHeight() <= 0) return;
    float[] fractions = new float[stops.size()];
    for (int i = 0; i < fractions.length; i++) fractions[i] = i / (float) (fractions.length - 1);
    Graphics2D g2 = (Graphics2D) graphics.create();
    try {
      g2.setPaint(
          new LinearGradientPaint(0, 0, getWidth(), 0, fractions, stops.toArray(Color[]::new)));
      g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 8, 8);
    } finally {
      g2.dispose();
    }
  }
}
