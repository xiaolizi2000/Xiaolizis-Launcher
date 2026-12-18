import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

public final class SkinModelPreview extends JPanel {
    private BufferedImage skin;
    private BufferedImage cape;
    private boolean slim;
    private float rotation = -0.22f;
    private float pitch = 0.12f;
    private double zoom = 1.0;
    private int panX;
    private int panY;
    private int dragX;
    private int dragY;
    private int dragButton;
    private ObjMesh loadedClassic;
    private ObjMesh loadedSlim;

    public SkinModelPreview() {
        setOpaque(true);
        try {
            loadedClassic = ObjMesh.load(new File(LauncherAPI.getLauncherResourceDirectory(), "Steve.obj"));
        } catch (IOException ex) {
            loadedClassic = null;
        }
        try {
            loadedSlim = ObjMesh.load(new File(LauncherAPI.getLauncherResourceDirectory(), "Alex.obj"));
        } catch (IOException ex) {
            loadedSlim = null;
        }
        setBackground(new Color(239, 246, 239));
        setPreferredSize(new Dimension(240, 300));
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                dragX = event.getX();
                dragY = event.getY();
                dragButton = event.getButton();
            }
            @Override public void mouseDragged(MouseEvent event) {
                int dx = event.getX() - dragX;
                int dy = event.getY() - dragY;
                if (dragButton == MouseEvent.BUTTON2 || dragButton == MouseEvent.BUTTON3
                        || (event.getModifiersEx() & MouseEvent.ALT_DOWN_MASK) != 0) {
                    panX += dx;
                    panY += dy;
                } else {
                    rotation += dx * 0.012f;
                    pitch = Math.max(-1.35f, Math.min(1.35f, pitch + dy * 0.01f));
                }
                dragX = event.getX();
                dragY = event.getY();
                repaint();
            }
            @Override public void mouseWheelMoved(MouseWheelEvent event) {
                zoom = Math.max(0.35, Math.min(4.0, zoom * Math.pow(1.12, -event.getPreciseWheelRotation())));
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        setToolTipText("左键拖动旋转，滚轮缩放，右键/中键或 Alt+拖动平移");
    }

    public void setPreview(BufferedImage skinImage, BufferedImage capeImage, boolean slimModel) {
        skin = skinImage;
        cape = capeImage;
        slim = slimModel;
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int centerX = getWidth() / 2;
        int top = 16;
        float side = (float) Math.sin(rotation);
        float front = Math.max(0.25f, Math.abs((float) Math.cos(rotation)));
        int faceDirection = side >= 0 ? 1 : -1;

        if (skin == null) {
            g.setColor(new Color(95, 110, 95));
            g.drawString("选择皮肤以预览", centerX - 42, getHeight() / 2);
            g.dispose();
            return;
        }

        ObjMesh mesh = slim ? loadedSlim : loadedClassic;
        if (mesh != null) {
            drawViewportGrid(g);
            drawObjMesh(g, mesh, skin, cape, centerX);
            g.setColor(new Color(63, 117, 69));
            g.setStroke(new BasicStroke(1f));
            g.drawRoundRect(4, 4, getWidth() - 9, getHeight() - 9, 18, 18);
            g.dispose();
            return;
        }

        int unit = Math.max(5, Math.min(getWidth() / 25, (getHeight() - 34) / 42));
        top = Math.max(16, (getHeight() - unit * 38) / 2);
        g.setColor(new Color(220, 233, 220));
        g.fillRoundRect(centerX - unit * 8, top + unit * 36, unit * 16, unit * 2, unit, unit);
        int headWidth = unit * 8;
        int limbWidth = unit * (slim ? 3 : 4);
        int bodyLeft = centerX - unit * 4;
        int headLeft = centerX - headWidth / 2;
        drawCape(g, centerX, top + unit * 17, unit, side);
        drawPart(g, 20, 20, 8, 12, bodyLeft, top + unit * 8,
            unit * 8, unit * 12, unit * 4, side, front, faceDirection, false);
        drawPart(g, 4, 20, 4, 12, centerX - unit * 4, top + unit * 20,
            unit * 4, unit * 12, unit * 4, side, front, faceDirection, false);
        drawPart(g, 20, 52, 4, 12, centerX, top + unit * 20,
            unit * 4, unit * 12, unit * 4, side, front, faceDirection, false);
        int armUvX = slim ? 44 : 44;
        int leftArmX = centerX - unit * 8 - limbWidth;
        int rightArmX = centerX + unit * 4;
        drawPart(g, armUvX, 20, slim ? 3 : 4, 12, leftArmX, top + unit * 8,
            limbWidth, unit * 12, unit * 4, side, front, faceDirection, false);
        drawPart(g, 36, 52, slim ? 3 : 4, 12, rightArmX, top + unit * 8,
            limbWidth, unit * 12, unit * 4, side, front, faceDirection, false);
        drawPart(g, 8, 8, 8, 8, headLeft, top,
            headWidth, unit * 8, unit * 8, side, front, faceDirection, true);
        g.setColor(new Color(63, 117, 69));
        g.setStroke(new BasicStroke(1f));
        g.drawRoundRect(4, 4, getWidth() - 9, getHeight() - 9, 18, 18);
        g.dispose();
    }

    private void drawObjMesh(Graphics2D g, ObjMesh mesh, BufferedImage skinTexture,
                             BufferedImage capeTexture, int centerX) {
        double cos = Math.cos(rotation);
        double sin = Math.sin(rotation);
        double cosPitch = Math.cos(pitch);
        double sinPitch = Math.sin(pitch);
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (ObjMesh.Vertex vertex : mesh.vertices) {
            double[] transformed = transform(vertex, cos, sin, cosPitch, sinPitch);
            minX = Math.min(minX, transformed[0]);
            maxX = Math.max(maxX, transformed[0]);
            minY = Math.min(minY, transformed[1]);
            maxY = Math.max(maxY, transformed[1]);
        }
        double modelWidth = Math.max(0.001, maxX - minX);
        double modelHeight = Math.max(0.001, maxY - minY);
        double modelScale = Math.min((getWidth() - 48.0) / modelWidth,
            (getHeight() - 48.0) / modelHeight) * zoom;
        double modelCenterX = centerX - (minX + maxX) * modelScale / 2.0 + panX;
        double modelCenterY = getHeight() / 2.0 + (minY + maxY) * modelScale / 2.0 + panY;

        List<ProjectedFace> faces = new ArrayList<>();
        for (ObjMesh.Face face : mesh.faces) {
            double avgDepth = 0;
            ProjectedFace projected = new ProjectedFace(face.vertices.size());
            for (int i = 0; i < face.vertices.size(); i++) {
                ObjMesh.Vertex source = face.vertices.get(i);
                double[] transformed = transform(source, cos, sin, cosPitch, sinPitch);
                avgDepth += transformed[2];
                int screenX = (int) Math.round(modelCenterX + transformed[0] * modelScale);
                int screenY = (int) Math.round(modelCenterY - transformed[1] * modelScale);
                projected.xPoints[i] = screenX;
                projected.yPoints[i] = screenY;
                if (i < face.uvs.size()) projected.uvs[i] = face.uvs.get(i);
            }
            projected.depth = avgDepth / face.vertices.size();
            projected.normal = face.normal;
            faces.add(projected);
        }
        ProjectedFace capeFace = null;
        BufferedImage capePanel = capeTexture == null ? null : capePanel(capeTexture);
        if (capeTexture != null) {
            ObjMesh.Vertex[] capeVertices = {
                new ObjMesh.Vertex(-0.34f, 1.62f, 0.17f),
                new ObjMesh.Vertex(0.34f, 1.62f, 0.17f),
                new ObjMesh.Vertex(0.34f, 0.48f, 0.27f),
                new ObjMesh.Vertex(-0.34f, 0.48f, 0.27f)
            };
            capeFace = new ProjectedFace(4);
            capeFace.uvs[0] = new ObjMesh.Uv(0, 1);
            capeFace.uvs[1] = new ObjMesh.Uv(1, 1);
            capeFace.uvs[2] = new ObjMesh.Uv(1, 0);
            capeFace.uvs[3] = new ObjMesh.Uv(0, 0);
            double capeDepth = 0;
            for (int i = 0; i < capeVertices.length; i++) {
                double[] transformed = transform(capeVertices[i], cos, sin, cosPitch, sinPitch);
                capeFace.xPoints[i] = (int) Math.round(modelCenterX + transformed[0] * modelScale);
                capeFace.yPoints[i] = (int) Math.round(modelCenterY - transformed[1] * modelScale);
                capeDepth += transformed[2];
            }
            capeFace.depth = capeDepth / capeVertices.length;
            faces.add(capeFace);
        }

        faces.sort(Comparator.comparingDouble((ProjectedFace face) -> face.depth).reversed());
        for (ProjectedFace face : faces) {
            Polygon polygon = new Polygon(face.xPoints, face.yPoints, face.xPoints.length);
            BufferedImage faceTexture = face == capeFace ? capePanel : skinTexture;
            if (faceTexture != null) {
                paintTexturedPolygon(g, polygon, face, faceTexture);
            } else {
                g.setColor(new Color(188, 202, 188));
                g.fillPolygon(polygon);
                g.setColor(new Color(70, 90, 70));
                g.drawPolygon(polygon);
            }
        }

        int shadowWidth = Math.max(12, (int) Math.round(modelWidth * modelScale * 0.8));
        int shadowY = (int) Math.round(modelCenterY - minY * modelScale + 5);
        g.setColor(new Color(220, 233, 220));
        g.fillOval(centerX - shadowWidth / 2, shadowY, shadowWidth, 8);
    }

    private static double[] transform(ObjMesh.Vertex vertex, double cos, double sin,
                                      double cosPitch, double sinPitch) {
        double x = vertex.x * cos - vertex.z * sin;
        double depth = vertex.x * sin + vertex.z * cos;
        double y = vertex.y - 1.0;
        return new double[]{x, y * cosPitch - depth * sinPitch, y * sinPitch + depth * cosPitch};
    }

    private static BufferedImage capePanel(BufferedImage texture) {
        if (texture.getWidth() == 64 && texture.getHeight() == 32) {
            return texture.getSubimage(1, 1, 10, 16);
        }
        return texture;
    }

    private void drawViewportGrid(Graphics2D g) {
        g.setColor(new Color(90, 125, 90, 28));
        int horizon = getHeight() * 3 / 4;
        for (int i = -4; i <= 4; i++) {
            int x = getWidth() / 2 + i * 24;
            g.drawLine(getWidth() / 2, horizon - 45, x, getHeight());
        }
        for (int i = 0; i < 5; i++) {
            int y = horizon + i * i * 5;
            if (y < getHeight()) g.drawLine(0, y, getWidth(), y);
        }
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(188, 70, 70, 150));
        g.drawLine(18, getHeight() - 18, 38, getHeight() - 18);
        g.setColor(new Color(70, 145, 85, 170));
        g.drawLine(18, getHeight() - 18, 18, getHeight() - 38);
        g.setColor(new Color(80, 110, 190, 170));
        g.drawLine(18, getHeight() - 18, 8, getHeight() - 28);
    }

    private void paintTexturedPolygon(Graphics2D g, Polygon polygon, ProjectedFace face,
                                      BufferedImage texture) {
        if (face.uvs.length != face.xPoints.length || face.uvs.length < 3) {
            g.setColor(new Color(188, 202, 188));
            g.fillPolygon(polygon);
            return;
        }

        for (int i = 1; i < face.xPoints.length - 1; i++) {
            int[] indices = {0, i, i + 1};
            Polygon triangle = new Polygon(
                new int[]{face.xPoints[0], face.xPoints[i], face.xPoints[i + 1]},
                new int[]{face.yPoints[0], face.yPoints[i], face.yPoints[i + 1]}, 3);
            ObjMesh.Uv uv0 = face.uvs[indices[0]];
            ObjMesh.Uv uv1 = face.uvs[indices[1]];
            ObjMesh.Uv uv2 = face.uvs[indices[2]];
            java.awt.geom.AffineTransform transform = textureTransform(
                uv0, uv1, uv2, triangle, texture.getWidth(), texture.getHeight());
            if (transform == null) continue;

            Graphics2D triangleGraphics = (Graphics2D) g.create();
            triangleGraphics.clip(triangle);
            triangleGraphics.drawImage(texture, transform, null);
            triangleGraphics.dispose();
        }
        g.setColor(new Color(35, 55, 35, 65));
        g.drawPolygon(polygon);
    }

    private static java.awt.geom.AffineTransform textureTransform(
            ObjMesh.Uv uv0, ObjMesh.Uv uv1, ObjMesh.Uv uv2, Polygon triangle,
            int textureWidth, int textureHeight) {
        double u0 = uv0.u * textureWidth;
        double u1 = uv1.u * textureWidth;
        double u2 = uv2.u * textureWidth;
        double v0 = (1.0 - uv0.v) * textureHeight;
        double v1 = (1.0 - uv1.v) * textureHeight;
        double v2 = (1.0 - uv2.v) * textureHeight;
        double determinant = (u1 - u0) * (v2 - v0) - (u2 - u0) * (v1 - v0);
        if (Math.abs(determinant) < 1e-9) return null;

        double x0 = triangle.xpoints[0], x1 = triangle.xpoints[1], x2 = triangle.xpoints[2];
        double y0 = triangle.ypoints[0], y1 = triangle.ypoints[1], y2 = triangle.ypoints[2];
        double m00 = ((x1 - x0) * (v2 - v0) - (x2 - x0) * (v1 - v0)) / determinant;
        double m01 = ((u1 - u0) * (x2 - x0) - (u2 - u0) * (x1 - x0)) / determinant;
        double m10 = ((y1 - y0) * (v2 - v0) - (y2 - y0) * (v1 - v0)) / determinant;
        double m11 = ((u1 - u0) * (y2 - y0) - (u2 - u0) * (y1 - y0)) / determinant;
        double m02 = x0 - m00 * u0 - m01 * v0;
        double m12 = y0 - m10 * u0 - m11 * v0;
        return new java.awt.geom.AffineTransform(m00, m10, m01, m11, m02, m12);
    }

    private static final class ObjMesh {
        final List<Vertex> vertices = new ArrayList<>();
        final List<Uv> uvs = new ArrayList<>();
        final List<Face> faces = new ArrayList<>();

        static ObjMesh load(File file) throws IOException {
            ObjMesh mesh = new ObjMesh();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] parts = line.split("\\s+");
                    if (parts[0].equals("v") && parts.length >= 4) {
                        mesh.vertices.add(new Vertex(Float.parseFloat(parts[1]),
                            Float.parseFloat(parts[2]), Float.parseFloat(parts[3])));
                    } else if (parts[0].equals("vt") && parts.length >= 3) {
                        mesh.uvs.add(new Uv(Float.parseFloat(parts[1]), Float.parseFloat(parts[2])));
                    } else if (parts[0].equals("f") && parts.length >= 4) {
                        Face face = new Face();
                        for (int i = 1; i < parts.length; i++) {
                            String[] indexes = parts[i].split("/");
                            int vertexIndex = Integer.parseInt(indexes[0]) - 1;
                            if (vertexIndex >= 0 && vertexIndex < mesh.vertices.size()) {
                                face.vertices.add(mesh.vertices.get(vertexIndex));
                            }
                            if (indexes.length >= 2 && !indexes[1].isEmpty()) {
                                int uvIndex = Integer.parseInt(indexes[1]) - 1;
                                if (uvIndex >= 0 && uvIndex < mesh.uvs.size()) {
                                    face.uvs.add(mesh.uvs.get(uvIndex));
                                }
                            }
                        }
                        if (face.vertices.size() >= 3) face.normal = faceNormal(face.vertices);
                        if (face.vertices.size() >= 3) mesh.faces.add(face);
                    }
                }
            }
            if (mesh.faces.isEmpty()) throw new IOException("OBJ 模型没有可绘制的面片: " + file.getName());
            return mesh;
        }

        private static double[] faceNormal(List<Vertex> vertices) {
            Vertex a = vertices.get(0), b = vertices.get(1), c = vertices.get(2);
            double ux = b.x - a.x, uy = b.y - a.y, uz = b.z - a.z;
            double vx = c.x - a.x, vy = c.y - a.y, vz = c.z - a.z;
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length == 0) return new double[]{0, 0, 1};
            return new double[]{nx / length, ny / length, nz / length};
        }

        static final class Vertex { final float x, y, z; Vertex(float x, float y, float z) { this.x=x;this.y=y;this.z=z; } }
        static final class Uv { final float u, v; Uv(float u, float v) { this.u=u;this.v=v; } }
        static final class Face { final List<Vertex> vertices=new ArrayList<>(); final List<Uv> uvs=new ArrayList<>(); double[] normal; }
    }

    private static final class ProjectedFace {
        final int[] xPoints, yPoints;
        final ObjMesh.Uv[] uvs;
        double depth;
        double[] normal;
        ProjectedFace(int count) { xPoints=new int[count]; yPoints=new int[count]; uvs=new ObjMesh.Uv[count]; }
    }

    private void drawCape(Graphics2D g, int centerX, int y, int unit, float side) {
        if (cape == null) return;
        int width = Math.max(2, Math.round(unit * 10 * Math.max(0.25f, Math.abs((float) Math.cos(rotation)))));
        int height = unit * 15;
        int offset = Math.round(side * unit * 4);
        g.drawImage(cape, centerX - width / 2 + offset, y, centerX + width / 2 + offset, y + height,
            0, 0, cape.getWidth(), cape.getHeight(), null);
    }

    private void drawPart(Graphics2D g, int u, int v, int textureWidth, int textureHeight,
                          int x, int y, int width, int height, int depth,
                          float side, float front, int faceDirection, boolean head) {
        if (skin == null || u + textureWidth > skin.getWidth() || v + textureHeight > skin.getHeight()) return;
        int faceWidth = Math.max(2, Math.round(width * front));
        int depthWidth = Math.max(2, Math.round(depth * Math.abs(side)));
        int shift = Math.round(side * depth * 0.5f);
        int faceX = x + shift;
        Polygon frontFace = new Polygon(
            new int[]{faceX, faceX + faceWidth, faceX + faceWidth, faceX},
            new int[]{y, y, y + height, y + height}, 4);
        Polygon sideFace;
        if (faceDirection > 0) {
            sideFace = new Polygon(
                new int[]{faceX + faceWidth, faceX + faceWidth + depthWidth, faceX + faceWidth + depthWidth, faceX + faceWidth},
                new int[]{y, y - depthWidth / 3, y + height - depthWidth / 3, y + height}, 4);
        } else {
            sideFace = new Polygon(
                new int[]{faceX, faceX - depthWidth, faceX - depthWidth, faceX},
                new int[]{y, y - depthWidth / 3, y + height - depthWidth / 3, y + height}, 4);
        }

        g.setColor(new Color(0, 0, 0, 28));
        g.fillPolygon(sideFace);
        g.setClip(frontFace);
        g.drawImage(skin, faceX, y, faceX + faceWidth, y + height,
            u, v, u + textureWidth, v + textureHeight, null);
        g.setClip(null);
        if (head) {
            int overlayU = u + 32;
            int overlayV = v;
            if (overlayU + textureWidth <= skin.getWidth() && overlayV + textureHeight <= skin.getHeight()) {
                g.setClip(frontFace);
                g.drawImage(skin, faceX, y, faceX + faceWidth, y + height,
                    overlayU, overlayV, overlayU + textureWidth, overlayV + textureHeight, null);
                g.setClip(null);
            }
        }
        g.setColor(new Color(35, 55, 35, 95));
        g.drawPolygon(frontFace);
    }
}
