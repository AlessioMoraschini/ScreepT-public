/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2020
 *
 *  AM-Design-Development - (Alessio Moraschini)
 * =========================================================================================
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions
 * and limitations under the License.
 */
package gui.commons.handlers;

import javax.swing.SwingUtilities;

import gui.commons.dialogutils.JOptionHelperExtended;
import initializer.configs.arch.InitOwner;
import resources.GeneralConfig;
import various.common.light.i18n.I18n;
import various.common.light.runtime.IParametricRunnable;
import various.common.light.runtime.ParametricExceptionThread;
import various.common.light.utility.log.SafeLogger;

public class AWTExceptionHandler implements Thread.UncaughtExceptionHandler{
	
	static SafeLogger logger = new SafeLogger(AWTExceptionHandler.class);
		
	public volatile static int N_OF_DIALOG_OPENED = 0;

	public static final String ERROR_FILE_REASONS = " reasons could be that file does not exist or contains errors ";
	public static final String CRITICAL_ERROR_MSG = "Critical error spotted: it's possible that Application won't behave normally, until next restart.\n ";
	
	IParametricRunnable doAfterError;
	Thread doAfterErrorThread;
	InitOwner initOwner;
	
	/** Shows the error and asks what to do: true if the user wants to close ScreepT */
	public static boolean askToClose(JOptionHelperExtended dialogs, Throwable t, boolean critical) {
		Object[] options = { I18n.t("err.close_app"), I18n.t("err.go_on") };
		String msg = (t instanceof OutOfMemoryError ? I18n.t("err.out_of_memory") + "\n\n" : "")
				+ I18n.t(critical ? "err.critical" : "err.not_critical") + "\n\n"
				+ I18n.fmt("err.report", GeneralConfig.MAIL_BUGS, GeneralConfig.WEBSITE) + "\n\n" + t.getClass().getCanonicalName();
		Object choice = critical ? dialogs.errorScroll(msg, I18n.t("common.an_error_occurred"), t, options, JOptionHelperExtended.YES_OR_NO)
				: dialogs.warnScroll(msg, I18n.t("common.an_error_occurred"), t, options, JOptionHelperExtended.YES_OR_NO);
		return options[0].equals(choice);
	}
	
	/**
	 * When an exception will be catched, if exception is critical then parametric runnable will be launched (parametricRun method invoked)
	 * @param doAfterError
	 */
	public AWTExceptionHandler(IParametricRunnable doAfterError, InitOwner initOwner) {
		this.doAfterError = doAfterError;
		this.initOwner = initOwner;
		
		registerExceptionHandler();
		
		Thread limitDecreaser = new Thread(new Runnable() {
			@Override
			public void run() {
				
				while (true) {
					try {
						// Ensure that will never be impossible to notify cause of stuck number over maximum
						// every K seconds decrease current N_OF_DIALOGS_OPENED
						decreaseCount();
						Thread.sleep(GeneralConfig.AWT_EVENT_CHECKER_DECREASE_LIMIT_PERIOD);
					} catch (InterruptedException e) {
						e.printStackTrace();
					} 
				}
			}
		}, "ErrorDialogs-limit");
		limitDecreaser.setDaemon(true);
		limitDecreaser.start(); // without it, after a few errors no other one was ever shown
	}
	
	public synchronized boolean checkAllowedAndUpdCount() {
		boolean isOk = N_OF_DIALOG_OPENED < GeneralConfig.MAX_N_OF_ERR_DIALOG_OPENED;
		N_OF_DIALOG_OPENED = (isOk)? N_OF_DIALOG_OPENED + 1 : N_OF_DIALOG_OPENED; 
		// avoid N times overflow... max is one more than max value
		N_OF_DIALOG_OPENED = (N_OF_DIALOG_OPENED >= GeneralConfig.MAX_N_OF_ERR_DIALOG_OPENED)? GeneralConfig.MAX_N_OF_ERR_DIALOG_OPENED+1 : N_OF_DIALOG_OPENED;
		return isOk;
	}
	
	public synchronized void decreaseCount() {
		// avoid negative values
		if(N_OF_DIALOG_OPENED > 0) {
			N_OF_DIALOG_OPENED -= 1;
		}
	}
	
	public void handle(Throwable t) {

		logger.error("AWT UNHANDLED EXCEPTION DETECTED: ", t);
		
		if(checkAllowedAndUpdCount()) {
			
			
			try {
			
				boolean critical = ParametricExceptionThread.isCriticalError(t);
				boolean kill = (critical || initOwner.getInitializer().getGenOpt().isExceptionAdvicesEnabled())
						&& askToClose(new JOptionHelperExtended(null), t, critical);
				
				// IF not kill then return back, Else call the parametricRun with current exception
				if (kill) {
					logger.error("AWT UNHANDLED EXCEPTION DETECTED: ", t);
					doAfterError.parametricRun(t);
				}
	
				
			} catch (Throwable t1) {
				// DON'T let the exception go out of here... it could cause loops
				
			}finally {
				decreaseCount();
			}

		} else {
			System.out.println("MAX NUMBER OF AWT ERROR MANAGERS REACHED: Cannot show more advices until current is closed");
		}
	}

	public void registerExceptionHandler() {
		Thread.setDefaultUncaughtExceptionHandler(this);
	    System.setProperty("sun.awt.exception.handler", AWTExceptionHandler.class.getName());
	  }

	@Override
	public void uncaughtException(Thread t, final Throwable e) {
		SwingUtilities.invokeLater(new Runnable() {
			public void run() {
				handle(e);
			}
		});
	}
}
