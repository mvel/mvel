import * as vscode from "vscode";
import { MvelKernel, VariableInfo } from "./mvelKernel";

export class MvelNotebookSerializer
  implements vscode.NotebookSerializer
{
  async deserializeNotebook(
    content: Uint8Array,
    _token: vscode.CancellationToken
  ): Promise<vscode.NotebookData> {
    const text = new TextDecoder().decode(content);
    if (!text.trim()) {
      return new vscode.NotebookData([
        new vscode.NotebookCellData(
          vscode.NotebookCellKind.Code,
          "",
          "mvel3"
        ),
      ]);
    }

    try {
      const raw = JSON.parse(text) as {
        cells: { kind: string; source: string; language?: string }[];
      };
      const cells = raw.cells.map((cell) => {
        const kind =
          cell.kind === "markdown"
            ? vscode.NotebookCellKind.Markup
            : vscode.NotebookCellKind.Code;
        return new vscode.NotebookCellData(
          kind,
          cell.source,
          cell.language ?? "mvel3"
        );
      });
      return new vscode.NotebookData(cells);
    } catch {
      return new vscode.NotebookData([
        new vscode.NotebookCellData(
          vscode.NotebookCellKind.Code,
          text,
          "mvel3"
        ),
      ]);
    }
  }

  async serializeNotebook(
    data: vscode.NotebookData,
    _token: vscode.CancellationToken
  ): Promise<Uint8Array> {
    const cells = data.cells.map((cell) => ({
      kind:
        cell.kind === vscode.NotebookCellKind.Markup ? "markdown" : "code",
      source: cell.value,
      language: cell.languageId,
    }));
    return new TextEncoder().encode(JSON.stringify({ cells }, null, 2));
  }
}

export class MvelNotebookController {
  private readonly controller: vscode.NotebookController;
  private kernel: MvelKernel | null = null;
  private executionOrder = 0;

  constructor() {
    this.controller = vscode.notebooks.createNotebookController(
      "mvel3-kernel",
      "mvel3-notebook",
      "MVEL3 Kernel"
    );
    this.controller.supportedLanguages = ["mvel3"];
    this.controller.supportsExecutionOrder = true;
    this.controller.executeHandler = this.executeHandler.bind(this);
  }

  dispose(): void {
    this.controller.dispose();
    this.kernel?.shutdown().catch(() => {});
  }

  private async ensureKernel(): Promise<MvelKernel> {
    if (this.kernel?.isRunning()) {
      return this.kernel;
    }

    this.kernel = new MvelKernel();

    this.kernel.setNotificationHandler((method, params) => {
      if (method === "stateUpdate") {
        this.handleStateUpdate(
          params as { context: string; variables: VariableInfo[] }
        );
      }
    });

    await this.kernel.start();
    return this.kernel;
  }

  private async executeHandler(
    cells: vscode.NotebookCell[],
    _notebook: vscode.NotebookDocument,
    _controller: vscode.NotebookController
  ): Promise<void> {
    for (const cell of cells) {
      await this.executeCell(cell);
    }
  }

  private async executeCell(cell: vscode.NotebookCell): Promise<void> {
    const execution = this.controller.createNotebookCellExecution(cell);
    execution.executionOrder = ++this.executionOrder;
    execution.start(Date.now());

    try {
      const kernel = await this.ensureKernel();
      const code = cell.document.getText();

      if (!code.trim()) {
        execution.end(true, Date.now());
        return;
      }

      const result = await kernel.execute(code);

      const outputItems: vscode.NotebookCellOutputItem[] = [];

      const display = formatResult(result.value, result.type, result.kind);
      outputItems.push(vscode.NotebookCellOutputItem.text(display));

      if (result.invalidated.length > 0) {
        outputItems.push(
          vscode.NotebookCellOutputItem.text(
            `⚠ Invalidated: ${result.invalidated.join(", ")}`,
          )
        );
      }

      execution.replaceOutput([
        new vscode.NotebookCellOutput(outputItems),
      ]);
      execution.end(true, Date.now());
    } catch (err) {
      const message =
        err instanceof Error ? err.message : String(err);
      execution.replaceOutput([
        new vscode.NotebookCellOutput([
          vscode.NotebookCellOutputItem.error(
            new Error(message)
          ),
        ]),
      ]);
      execution.end(false, Date.now());
    }
  }

  private handleStateUpdate(_update: {
    context: string;
    variables: VariableInfo[];
  }): void {
    // Future: update a variables panel or status bar
  }
}

function formatResult(value: string, type: string, kind: string): string {
  if (kind === "IMPORT") {
    return `import added`;
  }
  if (type === "void" || value === "null") {
    return value;
  }
  return `${value} : ${type}`;
}
