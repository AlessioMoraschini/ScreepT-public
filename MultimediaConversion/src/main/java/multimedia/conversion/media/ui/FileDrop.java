/**
 *
 * =========================================================================================
 *  Copyright (C) 2019-2026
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
package multimedia.conversion.media.ui;

import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.TransferHandler;

/** Accepts files dragged from the system */
public class FileDrop extends TransferHandler {

	private static final long serialVersionUID = 1L;

	private final transient Consumer<List<File>> target;

	public FileDrop(Consumer<List<File>> target) {
		this.target = target;
	}

	@Override
	public boolean canImport(TransferSupport support) {
		return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
	}

	@Override
	@SuppressWarnings("unchecked")
	public boolean importData(TransferSupport support) {
		if (!canImport(support)) {
			return false;
		}
		try {
			target.accept((List<File>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor));
			return true;
		} catch (Exception e) {
			return false;
		}
	}
}
