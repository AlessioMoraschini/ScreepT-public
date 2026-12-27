package various.common.light.easteregg.games.snake;

import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;

import various.common.light.easteregg.games.snake.Board.Level;
import various.common.light.easteregg.scores.EggLeaderboard;
import various.common.light.easteregg.scores.EggScores;
import various.common.light.gui.ScreenMemory;
import various.common.light.gui.WindowMargin;

/**
 * Based on the Java Snake game by Jan Bodnar (https://github.com/janbodnar/Java-Snake-Game), Copyright (c) 2020 Jan Bodnar,
 * BSD 2-Clause License, modified: see THIRD_PARTY_LICENSES.txt.
 */
public class Snake extends JFrame {
	private static final long serialVersionUID = -2575763564390459298L;

	public static Snake instance;

	Board board;
	JMenuBar menuBar;

	String title = "Snake";

	public Snake(String title) {
		init();
		setVisible(true);
		this.title = title != null ? title : "Snake";
		setTitle(this.title);
		instance = this;

		addWindowListener(new WindowAdapter() {

			@Override
			public void windowClosed(WindowEvent e) {
				instance = null;
			}

		});
    }

	public void init() {

		menuBar = new JMenuBar();
		initMenuBar(menuBar);
		setJMenuBar(menuBar);

		board = new Board(this);
		// ESC is a game key: no ESC-to-close (see GuiCommons EscapeToCloseHandler)
		getRootPane().putClientProperty("screept.escapeToClose.disabled", Boolean.TRUE);
		getRootPane().putClientProperty(WindowMargin.DISABLED_PROPERTY, Boolean.TRUE);
		add(board);

        setResizable(false);
        pack();

        ScreenMemory.centerOnLastScreen(this);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        setAlwaysOnTop(true);

        repaint();
	}

	public void initMenuBar(JMenuBar menuBar) {
		JMenu levelMenu = new JMenu("Level");
		menuBar.add(levelMenu);

		for(Level level : Level.values()) {
			JMenuItem levelChooser = new JMenuItem(level.name());
			levelChooser.addActionListener((e)->{
				board.setLevel(level);
			});

			levelMenu.add(levelChooser);
		}

		// the leaderboard of the easter egg games, always on the top right
		EggLeaderboard.addTo(menuBar, this, EggScores.SNAKE);
	}

	public void updateTitle(String toAdd) {
		setTitle(title + " - " + toAdd);
	}

    public static void main(String[] args) {

        EventQueue.invokeLater(new Runnable() {
            @Override
            public void run() {
                JFrame snakeRunner = new Snake("Snake Game");
                snakeRunner.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            }
        });
    }

    public static Snake getInstance(String title) {
    	Snake instance = Snake.instance != null ? Snake.instance : new Snake(title);
    	Snake.instance.setVisible(true);
    	instance.toFront();

    	return instance;
    }
}