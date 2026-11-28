package com.gpstracker.app.demo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Réseau routier SIMPLIFIÉ de Casablanca pour le mode démo : grands axes
 * (boulevards, corniche, autoroute urbaine) entre ~35 carrefours.
 *
 * Coordonnées APPROXIMATIVES (saisies à la main, sans données OpenStreetMap) :
 * les trajets suivent les grands axes, pas chaque rue au mètre près.
 * Classe Java pure : testable avec JUnit.
 */
public final class DemoRoads {

    public enum Kind { CITY, BOULEVARD, HIGHWAY }

    /** Carrefour / quartier. */
    public static final class Node {
        public final int id;
        public final String area;
        public final double lat;
        public final double lon;

        Node(int id, String area, double lat, double lon) {
            this.id = id;
            this.area = area;
            this.lat = lat;
            this.lon = lon;
        }
    }

    /** Tronçon de route entre deux carrefours (avec points intermédiaires). */
    public static final class Edge {
        public final int from;
        public final int to;
        public final String road;
        public final Kind kind;
        final double[][] shape; // lat/lon de from à to, extrémités comprises
        final double km;

        Edge(int from, int to, String road, Kind kind, double[][] shape) {
            this.from = from;
            this.to = to;
            this.road = road;
            this.kind = kind;
            this.shape = shape;
            double d = 0;
            for (int i = 1; i < shape.length; i++) {
                d += DemoSimulation.distanceKm(shape[i - 1][0], shape[i - 1][1], shape[i][0], shape[i][1]);
            }
            this.km = d;
        }
    }

    /** Un morceau de chemin à parcourir : ligne droite d'une catégorie de route. */
    public static final class Segment {
        public final double lat1;
        public final double lon1;
        public final double lat2;
        public final double lon2;
        public final Kind kind;
        public final double km;
        public final boolean endsAtCrossing; // fin de tronçon = carrefour (feu possible)

        Segment(double lat1, double lon1, double lat2, double lon2, Kind kind, boolean endsAtCrossing) {
            this.lat1 = lat1;
            this.lon1 = lon1;
            this.lat2 = lat2;
            this.lon2 = lon2;
            this.kind = kind;
            this.km = DemoSimulation.distanceKm(lat1, lon1, lat2, lon2);
            this.endsAtCrossing = endsAtCrossing;
        }
    }

    public static final List<Node> NODES = Collections.unmodifiableList(Arrays.asList(
            new Node(0, "Casa-Port", 33.5996, -7.6117),
            new Node(1, "Place Mohammed V", 33.5928, -7.6187),
            new Node(2, "Casa-Voyageurs", 33.5893, -7.5911),
            new Node(3, "Mosquée Hassan II", 33.6050, -7.6310),
            new Node(4, "Twin Center", 33.5867, -7.6327),
            new Node(5, "Maârif", 33.5815, -7.6360),
            new Node(6, "Racine", 33.5890, -7.6450),
            new Node(7, "Anfa", 33.5960, -7.6480),
            new Node(8, "Phare d'El Hank", 33.6060, -7.6520),
            new Node(9, "Aïn Diab", 33.5945, -7.6700),
            new Node(10, "Morocco Mall", 33.5775, -7.7050),
            new Node(11, "Bourgogne", 33.6000, -7.6380),
            new Node(12, "Gauthier", 33.5900, -7.6260),
            new Node(13, "Oasis", 33.5590, -7.6330),
            new Node(14, "Californie", 33.5385, -7.6260),
            new Node(15, "Sidi Maârouf", 33.5265, -7.6380),
            new Node(16, "Lissasfa", 33.5320, -7.6780),
            new Node(17, "Hay Hassani", 33.5650, -7.6800),
            new Node(18, "Oulfa", 33.5560, -7.6980),
            new Node(19, "Belvédère", 33.5960, -7.5920),
            new Node(20, "Derb Sultan", 33.5790, -7.6030),
            new Node(21, "Aïn Chock", 33.5470, -7.6010),
            new Node(22, "Ben M'Sick", 33.5640, -7.5720),
            new Node(23, "Hay Mohammadi", 33.5930, -7.5620),
            new Node(24, "Aïn Sebaâ", 33.6040, -7.5400),
            new Node(25, "Sidi Bernoussi", 33.6080, -7.5050),
            new Node(26, "Sidi Moumen", 33.5880, -7.5200),
            new Node(27, "Mers Sultan", 33.5840, -7.6150),
            new Node(28, "Maârif Ouest", 33.5790, -7.6510),
            new Node(29, "Échangeur Aïn Sebaâ", 33.5980, -7.5450),
            new Node(30, "Échangeur Hay Mohammadi", 33.5850, -7.5650),
            new Node(31, "Échangeur Casa-Voyageurs", 33.5790, -7.5880),
            new Node(32, "Échangeur Mers Sultan", 33.5700, -7.6080),
            new Node(33, "Échangeur Oasis", 33.5560, -7.6290),
            new Node(34, "Échangeur Sidi Maârouf", 33.5300, -7.6440),
            new Node(35, "Échangeur Lissasfa", 33.5310, -7.6700)));

    public static final List<Edge> EDGES;

    static {
        List<Edge> e = new ArrayList<>();
        Kind C = Kind.CITY;
        Kind B = Kind.BOULEVARD;
        Kind H = Kind.HIGHWAY;
        add(e, 0, 1, "Avenue des FAR", C);
        add(e, 0, 3, "Boulevard Sidi Mohammed Ben Abdellah", B);
        add(e, 1, 11, "Boulevard Moulay Youssef", B, 33.5965, -7.6280);
        add(e, 1, 12, "Boulevard d'Anfa", B);
        add(e, 12, 6, "Boulevard d'Anfa", B, 33.5895, -7.6360);
        add(e, 6, 7, "Boulevard d'Anfa", B);
        add(e, 4, 3, "Boulevard Zerktouni", B, 33.5955, -7.6302);
        add(e, 4, 12, "Boulevard Zerktouni", C);
        add(e, 4, 5, "Boulevard Al Massira Al Khadra", B);
        add(e, 5, 28, "Boulevard Al Massira Al Khadra", B);
        add(e, 28, 7, "Boulevard Ghandi", B, 33.5880, -7.6500);
        add(e, 3, 11, "Boulevard de la Corniche", B);
        add(e, 11, 8, "Boulevard de la Corniche", B, 33.6040, -7.6450);
        add(e, 8, 9, "Boulevard de la Corniche", B, 33.6000, -7.6610);
        add(e, 9, 10, "Boulevard de la Corniche", B, 33.5880, -7.6880);
        add(e, 7, 9, "Boulevard Moulay Rachid", B, 33.5950, -7.6590);
        add(e, 1, 19, "Boulevard Mohammed V", B, 33.5945, -7.6080);
        add(e, 19, 2, "Boulevard Mohammed V", C);
        add(e, 1, 27, "Boulevard Hassan II", B);
        add(e, 27, 13, "Boulevard Abdelmoumen", B, 33.5720, -7.6260);
        add(e, 5, 13, "Boulevard Brahim Roudani", B, 33.5700, -7.6350);
        add(e, 27, 20, "Boulevard Mohammed VI", B);
        add(e, 20, 21, "Boulevard Mohammed VI", B, 33.5620, -7.6010);
        add(e, 13, 14, "Boulevard Al Qods", B);
        add(e, 14, 15, "Boulevard Al Qods", B);
        add(e, 21, 14, "Boulevard Oued Tensift", C);
        add(e, 5, 17, "Route d'El Jadida", B, 33.5730, -7.6560);
        add(e, 17, 18, "Route d'El Jadida", B);
        add(e, 18, 16, "Boulevard de la Grande Ceinture", B);
        add(e, 17, 9, "Avenue de Hay Hassani", C, 33.5820, -7.6760);
        add(e, 2, 23, "Boulevard Moulay Ismaïl", B, 33.5930, -7.5760);
        add(e, 23, 24, "Boulevard Ali Yaâta", B);
        add(e, 24, 25, "Route de Rabat", B);
        add(e, 23, 26, "Boulevard Hay Mohammadi", C);
        add(e, 26, 25, "Boulevard Ahl Loghlam", B);
        add(e, 20, 22, "Boulevard Mohammed Bouzian", C);
        add(e, 22, 23, "Boulevard Driss El Harti", C);
        add(e, 22, 21, "Boulevard de la Grande Ceinture", B);
        // Autoroute urbaine (A3) et ses accès
        add(e, 29, 30, "Autoroute urbaine", H);
        add(e, 30, 31, "Autoroute urbaine", H);
        add(e, 31, 32, "Autoroute urbaine", H);
        add(e, 32, 33, "Autoroute urbaine", H);
        add(e, 33, 34, "Autoroute urbaine", H, 33.5420, -7.6370);
        add(e, 34, 35, "Autoroute urbaine", H);
        add(e, 29, 24, "Bretelle d'Aïn Sebaâ", C);
        add(e, 30, 23, "Bretelle de Hay Mohammadi", C);
        add(e, 31, 2, "Bretelle de Casa-Voyageurs", C);
        add(e, 32, 27, "Bretelle de Mers Sultan", C);
        add(e, 32, 20, "Bretelle de Derb Sultan", C);
        add(e, 33, 13, "Bretelle de l'Oasis", C);
        add(e, 34, 15, "Bretelle de Sidi Maârouf", C);
        add(e, 35, 16, "Bretelle de Lissasfa", C);
        EDGES = Collections.unmodifiableList(e);
    }

    private DemoRoads() {
    }

    private static void add(List<Edge> list, int a, int b, String road, Kind kind, double... waypoints) {
        double[][] shape = new double[2 + waypoints.length / 2][];
        shape[0] = new double[]{NODES.get(a).lat, NODES.get(a).lon};
        for (int i = 0; i < waypoints.length / 2; i++) {
            shape[i + 1] = new double[]{waypoints[2 * i], waypoints[2 * i + 1]};
        }
        shape[shape.length - 1] = new double[]{NODES.get(b).lat, NODES.get(b).lon};
        list.add(new Edge(a, b, road, kind, shape));
    }

    /** Vitesse moyenne de planification (km/h) : l'autoroute est plus rapide. */
    static double plannedSpeed(Kind kind) {
        switch (kind) {
            case HIGHWAY: return 80;
            case BOULEVARD: return 45;
            default: return 30;
        }
    }

    /** Chemin le plus RAPIDE de a à b (Dijkstra sur le temps de parcours). */
    public static List<Segment> route(int a, int b) {
        int n = NODES.size();
        double[] time = new double[n];
        Edge[] via = new Edge[n];
        Arrays.fill(time, Double.MAX_VALUE);
        time[a] = 0;
        PriorityQueue<double[]> queue = new PriorityQueue<>((x, y) -> Double.compare(x[1], y[1]));
        queue.add(new double[]{a, 0});
        while (!queue.isEmpty()) {
            double[] current = queue.poll();
            int u = (int) current[0];
            if (current[1] > time[u]) {
                continue;
            }
            for (Edge e : EDGES) {
                int v = e.from == u ? e.to : e.to == u ? e.from : -1;
                if (v < 0) {
                    continue;
                }
                double t = time[u] + e.km / plannedSpeed(e.kind);
                if (t < time[v]) {
                    time[v] = t;
                    via[v] = e;
                    queue.add(new double[]{v, t});
                }
            }
        }
        // Reconstitution du chemin (de b vers a), puis découpe en segments droits
        List<Edge> edges = new ArrayList<>();
        List<Boolean> forward = new ArrayList<>();
        for (int v = b; v != a; ) {
            Edge e = via[v];
            if (e == null) {
                return new ArrayList<>(); // pas de chemin (n'arrive pas : graphe connexe)
            }
            boolean fwd = e.to == v;
            edges.add(0, e);
            forward.add(0, fwd);
            v = fwd ? e.from : e.to;
        }
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            double[][] pts = e.shape.clone();
            if (!forward.get(i)) {
                pts = reversed(pts);
            }
            for (int k = 1; k < pts.length; k++) {
                segments.add(new Segment(pts[k - 1][0], pts[k - 1][1], pts[k][0], pts[k][1], e.kind,
                        k == pts.length - 1));
            }
        }
        return segments;
    }

    private static double[][] reversed(double[][] pts) {
        double[][] r = new double[pts.length][];
        for (int i = 0; i < pts.length; i++) {
            r[i] = pts[pts.length - 1 - i];
        }
        return r;
    }

    /** Adresse approximative : "Boulevard Zerktouni, Twin Center, Casablanca". */
    public static String address(double lat, double lon) {
        Node nearest = NODES.get(0);
        double best = Double.MAX_VALUE;
        for (Node node : NODES) {
            double d = DemoSimulation.distanceKm(lat, lon, node.lat, node.lon);
            if (d < best) {
                best = d;
                nearest = node;
            }
        }
        String area = nearest.area.startsWith("Échangeur ") ? nearest.area.substring(10) : nearest.area;
        if (best < 0.15) {
            return area + ", Casablanca"; // sur le carrefour lui-même
        }
        Edge road = null;
        double bestRoad = Double.MAX_VALUE;
        for (Edge e : EDGES) {
            for (int k = 1; k < e.shape.length; k++) {
                double d = distanceToSegmentKm(lat, lon, e.shape[k - 1], e.shape[k]);
                if (d < bestRoad) {
                    bestRoad = d;
                    road = e;
                }
            }
        }
        return (road != null && bestRoad < 0.3 ? road.road + ", " : "") + area + ", Casablanca";
    }

    static double distanceToSegmentKm(double lat, double lon, double[] a, double[] b) {
        // Projection plane locale (suffisant à l'échelle d'une ville)
        double kx = 111.32 * Math.cos(Math.toRadians(lat));
        double ky = 111.32;
        double ax = (a[1] - lon) * kx;
        double ay = (a[0] - lat) * ky;
        double bx = (b[1] - lon) * kx;
        double by = (b[0] - lat) * ky;
        double dx = bx - ax;
        double dy = by - ay;
        double len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
        double px = ax + t * dx;
        double py = ay + t * dy;
        return Math.sqrt(px * px + py * py);
    }
}
