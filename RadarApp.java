// ###############################################################
//  SECTION 1: SETUP AND WINDOW
//  Sets up the app window with labels, buttons, and the two
//  radar panels. Handles the START/STOP button logic.
//################################################################
import javax.swing.*;           // gives us windows, buttons, labels, panels
import javax.swing.Timer;       // needed so Java picks the right Timer
import java.awt.*;              // gives us colours, fonts, and drawing tools
import java.util.*;             // gives us lists, maps, and other data structures
import java.util.List;          // needed so Java picks the right List

// main class — extends JFrame so it becomes a window
public class RadarApp extends JFrame {

    // settings for connecting to the Arduino
    static final String COM_PORT    = "COM3";   // USB port Arduino is plugged into
    static final int    BAUD        = 9600;     // communication speed (must match Arduino)
    static final int    MAX_DIST_CM = 200;      // max distance the sensor can read

    // text labels shown on the screen
    private JLabel  lblStatus, lblData;
    // the start/stop button
    private JButton btnOnOff;

    // the two radar displays shown side by side
    private final LiveRadar   radar   = new LiveRadar();    // left — spinning needle with blips
    private final LiveHeatmap heatmap = new LiveHeatmap();  // right — glowing heatmap

    // false = paused, true = scanning. starts paused until you press START
    private boolean scanning = false;

    // launches the app — creates the window on the correct thread
    static void main() { SwingUtilities.invokeLater(RadarApp::new); }

    // runs when the app starts — builds the window then starts reading Arduino data
    RadarApp() {
        buildWindow();
        // reads Arduino on a separate thread so the screen doesn't freeze
        new Thread(this::runSerial, "serial").start();
    }

    // puts together the full window layout
    void buildWindow() {
        setTitle("RADAR — HC-SR04");                          // title bar text
        setDefaultCloseOperation(EXIT_ON_CLOSE);              // clicking X closes the app
        getContentPane().setBackground(Color.BLACK);          // black background
        setLayout(new BorderLayout());                        // top, centre, bottom layout

        // ── TOP BAR: connection status + live angle/distance ─────────────
        JPanel top = new JPanel(new GridLayout(1, 2));        // 1 row, 2 columns
        top.setBackground(new Color(6, 18, 6));               // dark green background
        top.setBorder(BorderFactory.createMatteBorder(        // thin green line underneath
                0, 0, 1, 0, new Color(0, 180, 40, 70)));
        lblStatus = lbl("⬤  Connecting…", Color.YELLOW, 12); // yellow while connecting
        lblData   = lbl("angle: —   dist: —", new Color(0, 255, 80), 12); // shows live readings
        top.add(lblStatus);
        top.add(lblData);
        add(top, BorderLayout.NORTH);                         // place at the top of the window

        // ── CENTRE: two radar circles side by side ───────────────────────
        JPanel centre = new JPanel(new GridLayout(1, 2, 4, 0)); // 1 row, 2 columns, 4px gap
        centre.setBackground(Color.BLACK);
        centre.add(box("LIVE RADAR", radar));                    // left panel
        centre.add(box("LIVE HEATMAP  (brighter = more hits)", heatmap)); // right panel
        add(centre, BorderLayout.CENTER);                        // place in the middle

        // ── BOTTOM BAR: hint text + start/stop button ────────────────────
        JPanel bottom = new JPanel(new BorderLayout());        // left side + right side layout
        bottom.setBackground(new Color(4, 12, 4));             // very dark green
        bottom.setBorder(BorderFactory.createMatteBorder(      // thin green line above it
                1, 0, 0, 0, new Color(0, 180, 40, 60)));

        // hint text shown at the bottom left telling the user what to do
        JLabel hint = lbl("  Press START to begin scanning", new Color(0, 200, 60), 11);
        hint.setFont(new Font("Courier New", Font.PLAIN, 11));
        hint.setHorizontalAlignment(SwingConstants.LEFT);  // text sticks to the left side

        // the START/STOP button — starts as a green START button
        btnOnOff = new JButton("▶  START");
        btnOnOff.setForeground(new Color(0, 255, 70));     // green text
        btnOnOff.setBackground(new Color(0, 40, 0));       // dark green background
        btnOnOff.setFont(new Font("Courier New", Font.BOLD, 12));
        btnOnOff.setFocusPainted(false);                   // removes the ugly box around the text when clicked
        btnOnOff.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(0, 180, 40, 60)),  // green line on the left
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));  // padding inside the button
        btnOnOff.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));  // shows a hand when you hover
        btnOnOff.addActionListener(e -> toggle());  // when clicked, call toggle()

        bottom.add(hint,     BorderLayout.CENTER);  // hint text fills the left side
        bottom.add(btnOnOff, BorderLayout.EAST);    // button goes on the right
        add(bottom, BorderLayout.SOUTH);            // place the bottom bar at the bottom

        pack();                        // resizes the window to fit everything nicely
        setLocationRelativeTo(null);   // centres the window on the screen
        setVisible(true);              // actually shows the window
    }

    // wraps a panel with a title label above it
    // used to put "LIVE RADAR" and "LIVE HEATMAP" text above each circle
    JPanel box(String title, JPanel content) {
        JPanel p = new JPanel(new BorderLayout(0, 2));
        p.setBackground(Color.BLACK);
        JLabel t = new JLabel(title, SwingConstants.CENTER);  // centred title text
        t.setForeground(new Color(0, 255, 70, 150));          // slightly faded green
        t.setFont(new Font("Courier New", Font.BOLD, 11));
        t.setBorder(BorderFactory.createEmptyBorder(4, 0, 2, 0));  // small gap above and below
        p.add(t,       BorderLayout.NORTH);    // title at the top
        p.add(content, BorderLayout.CENTER);   // radar panel fills the rest
        return p;
    }

    // creates a green label — used everywhere in the app for consistent styling
    JLabel lbl(String text, Color fg, int size) {
        JLabel l = new JLabel(text, SwingConstants.CENTER);  // centred text
        l.setForeground(fg);                                 // text colour
        l.setFont(new Font("Courier New", Font.BOLD, size)); // monospaced font
        l.setBackground(new Color(6, 18, 6));                // dark green background
        l.setOpaque(true);                                   // needed for the background to show
        l.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));  // padding
        return l;
    }

    // called when the START/STOP button is pressed
    // flips scanning on or off
    void toggle() {
        scanning = !scanning;  // flip the boolean — if it was false, now it's true, and vice versa
        if (scanning) {
            // turned ON — change button to red STOP
            btnOnOff.setText("⏹  STOP");
            btnOnOff.setForeground(Color.RED);
            btnOnOff.setBackground(new Color(60, 0, 0));  // dark red background
        } else {
            // turned OFF — change button back to green START
            btnOnOff.setText("▶  START");
            btnOnOff.setForeground(new Color(0, 255, 70));
            btnOnOff.setBackground(new Color(0, 40, 0));
            heatmap.reset();  // clear all heatmap data so next scan is fresh
            radar.reset();    // clear all blips from the radar
        }
    }

    // ############################################################
    //  SECTION 2: READING DATA FROM ARDUINO
    //  Connects to the Arduino over USB and reads angle + distance
    //  values. Runs on a separate thread so the screen stays smooth.
    // connects to the Arduino and reads data line by line forever
    // runs on a separate thread so the window doesn't freeze
    //############################################################

    void runSerial() {
        try {
            // tell Windows how to talk to the Arduino
            // sets speed to 9600, no parity, 8 data bits, 1 stop bit
            new ProcessBuilder("cmd.exe", "/c", "mode", COM_PORT + ":",
                    "BAUD=" + BAUD, "PARITY=N", "DATA=8", "STOP=1")
                    .redirectErrorStream(true).start().waitFor();

            // open the USB port so we can read from it
            var fis = new java.io.FileInputStream("\\\\.\\" + COM_PORT);
            var sc  = new java.util.Scanner(fis);  // scanner reads one line at a time

            // update the top label to show we're connected
            ui(() -> {
                lblStatus.setText("⬤  Connected — " + COM_PORT);
                lblStatus.setForeground(new Color(0, 255, 80));  // green = connected
            });

            // keep reading lines from Arduino forever
            while (sc.hasNextLine()) {
                String raw = sc.nextLine().trim();  // read one line and clean it up
                if (raw.isEmpty()) continue;        // skip blank lines

                // pull all the numbers out of the line
                // doesn't matter what format Arduino sends
                // "90 45" or "90,45" or "Angle:90 Dist:45" all work
                var m = java.util.regex.Pattern.compile("\\d+").matcher(raw);
                List<Integer> nums = new ArrayList<>();
                while (m.find()) nums.add(Integer.parseInt(m.group()));
                if (nums.size() < 2) continue;  // need at least 2 numbers (angle + distance)

                // first number = angle, second number = distance
                int angle    = nums.get(0) % 360;                      // keep angle between 0-359
                int distance = Math.min(nums.get(1), MAX_DIST_CM);     // cap distance at 200cm

                // only process data if scanning is turned on
                if (scanning) {
                    radar.feed(angle, distance);    // send to the live radar
                    heatmap.feed(angle, distance);  // send to the heatmap
                    final int a = angle, d = distance;
                    // update the top label with the latest reading
                    ui(() -> {
                        String zone = d < 20 ? "CLOSE ⚠" : d < 80 ? "MEDIUM" : "FAR";
                        lblData.setText("  angle: " + a + "°   dist: " + d + "cm   [" + zone + "]");
                    });
                }
            }

        } catch (Exception e) {
            // if anything goes wrong, show the error in red at the top
            ui(() -> {
                lblStatus.setText("⬤  ERROR: " + e.getMessage());
                lblStatus.setForeground(Color.RED);
            });
        }
    }

    // shortcut to safely update the screen from the background thread
    // all screen updates in Java must happen on the main UI thread
    void ui(Runnable r) { SwingUtilities.invokeLater(r); }

    // #############################################################################
    //  SECTION 3: LIVE RADAR PANEL
    //  Draws the left radar circle with the spinning green needle
    //  and glowing dots that fade from green to red over 8 seconds.
    // the live radar panel — draws the spinning green needle and glowing dots
    //##############################################################################
    static class LiveRadar extends JPanel {
        // a Blip is one detected object — stores its angle, distance, and when it was seen
        record Blip(int angle, int dist, long born) {}
        private final List<Blip> blips = new ArrayList<>();  // all dots currently on screen
        private double sweepDeg = 0;                          // where the needle is pointing
        private static final long  LIFE  = 8_000;            // dots disappear after 8 seconds
        private static final int   TRAIL = 55;               // how many degrees of green glow behind the needle

        // colours used in the radar
        private static final Color G  = new Color(0,255,70);       // bright green
        private static final Color GD = new Color(0,255,70,35);    // faint green for grid lines
        private static final Color GR = new Color(0,255,70,90);    // medium green for the outer ring
        private static final Color GL = new Color(0,255,70,120);   // green for text labels

        LiveRadar() {
            setBackground(Color.BLACK);
            setPreferredSize(new Dimension(500, 500));
            // redraws the screen 60 times per second so animation looks smooth
            new Timer(16,  e -> repaint()).start();
            // every 100ms, removes dots that have been on screen for more than 8 seconds
            new Timer(100, e -> { long n = System.currentTimeMillis();
                synchronized (blips) { blips.removeIf(b -> n - b.born > LIFE); }}).start();
        }

        // called when new data comes in from Arduino
        // moves the needle to the new angle and places a dot at the detected distance
        void feed(int angle, int dist) {
            sweepDeg = angle;  // move the needle
            synchronized (blips) {
                // remove any old dot that's at roughly the same angle (within 4 degrees)
                blips.removeIf(b -> Math.abs(b.angle - angle) < 4);
                // add a new dot if the distance is within range
                if (dist < MAX_DIST_CM) blips.add(new Blip(angle, dist, System.currentTimeMillis()));
            }
        }

        // clears everything — called when STOP is pressed
        void reset() {
            synchronized (blips) { blips.clear(); }
            sweepDeg = 0;
        }

        // this is called automatically by Java whenever the screen needs to be redrawn
        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            var g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);  // makes lines smooth
            int cx = getWidth()/2, cy = getHeight()/2, r = Math.min(cx,cy) - 30;  // centre and radius of the circle
            // draw everything in order — background first, dots last so they appear on top
            grid(g,cx,cy,r); trail(g,cx,cy,r); needle(g,cx,cy,r); blips(g,cx,cy,r); ring(g,cx,cy,r);
        }

        // draws the background — distance rings, cross lines, and labels
        void grid(Graphics2D g, int cx, int cy, int r) {
            g.setStroke(new BasicStroke(0.8f));
            // draw 4 distance rings (one for each 50cm)
            for (int i=1;i<=4;i++){int ri=r*i/4;g.setColor(i==4?GR:GD);g.drawOval(cx-ri,cy-ri,ri*2,ri*2);}
            // draw the horizontal and vertical cross lines
            g.setColor(GD); g.drawLine(cx-r,cy,cx+r,cy); g.drawLine(cx,cy-r,cx,cy+r);
            // draw the distance labels next to each ring (50cm, 100cm, etc.)
            g.setFont(new Font("Courier New",Font.PLAIN,9)); g.setColor(GL);
            for (int i=1;i<=4;i++){int ri=r*i/4;g.drawString((MAX_DIST_CM/4*i)+"cm",cx+3,cy-ri+10);}
            // draw the degree labels around the edge (0°, 30°, 60°, etc.)
            for (int deg=0;deg<360;deg+=30){
                double rad=Math.toRadians(deg);
                int lx=cx+(int)((r+14)*Math.cos(rad)),ly=cy-(int)((r+14)*Math.sin(rad));
                String lb=deg+"°"; g.drawString(lb,lx-g.getFontMetrics().stringWidth(lb)/2,ly+4);
            }
        }

        // draws the green glow that trails behind the needle as it moves
        // each piece of the trail gets dimmer the further it is from the needle
        void trail(Graphics2D g, int cx, int cy, int r) {
            for (int i=0;i<TRAIL;i++){
                float a=(TRAIL-i)/(float)TRAIL*0.28f;  // brightness fades further from needle
                double a1=Math.toRadians(sweepDeg-i), a2=Math.toRadians(sweepDeg-i-1);
                g.setColor(new Color(0f,1f,0.27f,a));
                // each piece of the trail is a thin triangle slice
                g.fillPolygon(new int[]{cx,cx+(int)(r*Math.cos(a1)),cx+(int)(r*Math.cos(a2))},
                        new int[]{cy,cy-(int)(r*Math.sin(a1)),cy-(int)(r*Math.sin(a2))},3);
            }
        }

        // draws the main needle line pointing at the current angle
        void needle(Graphics2D g, int cx, int cy, int r) {
            double rad=Math.toRadians(sweepDeg);
            int ex=cx+(int)(r*Math.cos(rad)), ey=cy-(int)(r*Math.sin(rad));  // endpoint of the needle
            // wide dim glow behind the needle
            g.setColor(new Color(0,255,70,35)); g.setStroke(new BasicStroke(6f)); g.drawLine(cx,cy,ex,ey);
            // solid green line on top
            g.setColor(new Color(0,255,70,210)); g.setStroke(new BasicStroke(1.8f)); g.drawLine(cx,cy,ex,ey);
            // bright white tip at the very end
            g.setColor(Color.WHITE); g.setStroke(new BasicStroke(1f));
            g.drawLine(cx+(int)(r*0.87*Math.cos(rad)),cy-(int)(r*0.87*Math.sin(rad)),ex,ey);
        }

        // draws all the detected object dots
        void blips(Graphics2D g, int cx, int cy, int r) {
            long now=System.currentTimeMillis(); List<Blip> snap;
            synchronized (blips){snap=new ArrayList<>(blips);}
            for (Blip b:snap){
                // age goes from 0 (just appeared) to 1 (about to disappear)
                float age=(now-b.born)/(float)LIFE, alpha=Math.max(0,1f-age);
                // calculate where on screen this dot should be drawn
                double rad=Math.toRadians(b.angle);
                double frac=Math.min(1.0,(double)b.dist/MAX_DIST_CM);  // how far from centre (0 = centre, 1 = edge)
                int bx=cx+(int)(r*frac*Math.cos(rad)), by=cy-(int)(r*frac*Math.sin(rad));
                // outer glow around the dot
                g.setColor(new Color(0f,1f,0.27f,alpha*0.22f)); g.fillOval(bx-13,by-13,26,26);
                // the dot itself — starts green, turns red as it gets older
                g.setColor(new Color(Math.min(1f,age*2.2f),Math.max(0f,1f-age*1.6f),0f,Math.min(1f,alpha+0.25f)));
                g.fillOval(bx-5,by-5,10,10);
                // show the distance label next to the dot while it's still bright
                if (alpha>0.5f){g.setFont(new Font("Courier New",Font.BOLD,9));
                    g.setColor(new Color(0f,1f,0.27f,alpha)); g.drawString(b.dist+"cm",bx+7,by-3);}
            }
        }

        // draws the bright green border ring and the white dot in the centre
        void ring(Graphics2D g, int cx, int cy, int r) {
            g.setColor(G); g.setStroke(new BasicStroke(2f)); g.drawOval(cx-r,cy-r,r*2,r*2);
            g.setColor(Color.WHITE); g.fillOval(cx-2,cy-2,4,4);  // tiny white centre dot
        }
    }

    //#########################################################
    // SECTION 4: LIVE HEATMAP PANEL
    //  Draws the right radar circle. Groups detections by location
    // and makes spots glow bigger and brighter the more they're hit.
    //the heatmap panel: shows where objects were detected the most
    // spots that get detected over and over glow bigger and brighter
    // ################################################################
    static class LiveHeatmap extends JPanel {
        // buckets stores how many times each spot was detected
        // the key is a number that represents a small area (5 degrees x 10cm)
        // the value is how many times something was seen there
        private final Map<Integer,Integer> buckets = new HashMap<>();
        private int maxHits = 1;  // the highest hit count so far (used to scale brightness)

        // same colours as the radar
        private static final Color G  = new Color(0,255,70);       // bright green
        private static final Color GD = new Color(0,255,70,35);    // faint green for grid
        private static final Color GR = new Color(0,255,70,90);    // medium green for outer ring
        private static final Color GL = new Color(0,255,70,120);   // green for labels

        LiveHeatmap() {
            setBackground(Color.BLACK);
            setPreferredSize(new Dimension(500, 500));
            // redraws the heatmap 20 times per second so new blobs appear quickly
            new Timer(50, e -> repaint()).start();
        }

        // called when new data comes in from Arduino
        // adds one hit to the bucket for this angle/distance area
        void feed(int angle, int dist) {
            // create a key that groups nearby readings together
            // angles are grouped in chunks of 5 degrees, distances in chunks of 10cm
            int key = (angle / 5) * 1000 + (dist / 10);
            synchronized (buckets) {
                int h = buckets.getOrDefault(key, 0) + 1;  // add 1 to the count
                buckets.put(key, h);
                if (h > maxHits) maxHits = h;  // keep track of the highest count
            }
        }

        // clears everything — called when STOP is pressed
        void reset() {
            synchronized (buckets) { buckets.clear(); maxHits = 1; }
        }

        // draws the heatmap — called automatically by Java
        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            var g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);  // smooth lines
            int cx = getWidth()/2, cy = getHeight()/2, r = Math.min(cx,cy) - 30;  // centre and radius

            // draw the same background grid as the radar
            g.setStroke(new BasicStroke(0.8f));
            // 4 distance rings
            for (int i=1;i<=4;i++){int ri=r*i/4;g.setColor(i==4?GR:GD);g.drawOval(cx-ri,cy-ri,ri*2,ri*2);}
            // cross lines
            g.setColor(GD); g.drawLine(cx-r,cy,cx+r,cy); g.drawLine(cx,cy-r,cx,cy+r);
            // distance labels
            g.setFont(new Font("Courier New",Font.PLAIN,9)); g.setColor(GL);
            for (int i=1;i<=4;i++){int ri=r*i/4;g.drawString((MAX_DIST_CM/4*i)+"cm",cx+3,cy-ri+10);}
            // degree labels around the edge
            for (int deg=0;deg<360;deg+=30){
                double rad=Math.toRadians(deg);
                int lx=cx+(int)((r+14)*Math.cos(rad)),ly=cy-(int)((r+14)*Math.sin(rad));
                String lb=deg+"°"; g.drawString(lb,lx-g.getFontMetrics().stringWidth(lb)/2,ly+4);
            }

            // take a copy of the current data so we can draw it safely
            Map<Integer,Integer> snap;
            synchronized (buckets) { snap = new HashMap<>(buckets); }
            int mh = Math.max(1, maxHits);  // avoid dividing by zero

            // draw a glowing blob for each spot that was detected
            for (Map.Entry<Integer,Integer> e : snap.entrySet()) {
                int key   = e.getKey();
                int hits  = e.getValue();
                int angle = (key/1000)*5 + 2;   // get the centre angle of this bucket
                int dist  = (key%1000)*10 + 5;  // get the centre distance of this bucket
                // intensity goes from 0.0 (barely seen) to 1.0 (most seen spot)
                float intensity = (float) hits / mh;

                // figure out where on screen to draw this blob
                double rad  = Math.toRadians(angle);
                double frac = Math.min(1.0, (double) dist / MAX_DIST_CM);  // 0 = centre, 1 = edge
                int bx = cx + (int)(r*frac*Math.cos(rad));
                int by = cy - (int)(r*frac*Math.sin(rad));

                // outer glow — gets bigger and brighter the more times this spot was detected
                int gs = 12 + (int)(intensity * 26);  // glow size grows with intensity
                g.setColor(new Color(0f, 1f, 0.3f, intensity * 0.4f));
                g.fillOval(bx-gs/2, by-gs/2, gs, gs);
                // solid core dot in the middle
                g.setColor(new Color(0f, 0.35f+intensity*0.65f, intensity*0.2f, 0.5f+intensity*0.5f));
                g.fillOval(bx-5, by-5, 10, 10);
            }

            // bright green border ring around the outside
            g.setColor(G); g.setStroke(new BasicStroke(2f));
            g.drawOval(cx-r,cy-r,r*2,r*2);
            // tiny white dot in the centre
            g.setColor(Color.WHITE); g.fillOval(cx-2,cy-2,4,4);
        }
    }
}
