import * as vscode from "vscode";
import { MvelNotebookSerializer, MvelNotebookController } from "./notebookProvider";

let controller: MvelNotebookController | undefined;

export function activate(context: vscode.ExtensionContext): void {
  context.subscriptions.push(
    vscode.workspace.registerNotebookSerializer(
      "mvel3-notebook",
      new MvelNotebookSerializer()
    )
  );

  controller = new MvelNotebookController();
  context.subscriptions.push({ dispose: () => controller?.dispose() });
}

export function deactivate(): void {
  controller?.dispose();
  controller = undefined;
}
