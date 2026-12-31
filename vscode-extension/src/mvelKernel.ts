import { ChildProcess, spawn } from "child_process";
import { createInterface, Interface } from "readline";

export interface ExecuteResult {
  value: string;
  type: string;
  snippetId: string;
  kind: string;
  invalidated: string[];
}

export interface VariableInfo {
  name: string;
  value: string;
  type: string;
}

interface JsonRpcRequest {
  jsonrpc: "2.0";
  id: number;
  method: string;
  params: Record<string, unknown>;
}

interface JsonRpcResponse {
  jsonrpc: "2.0";
  id: number;
  result?: unknown;
  error?: { code: number; message: string };
}

export type NotificationHandler = (
  method: string,
  params: Record<string, unknown>
) => void;

export class MvelKernel {
  private process: ChildProcess | null = null;
  private reader: Interface | null = null;
  private nextId = 1;
  private pending = new Map<
    number,
    {
      resolve: (value: unknown) => void;
      reject: (reason: Error) => void;
    }
  >();
  private onNotification: NotificationHandler | null = null;

  constructor(
    private readonly javaCommand: string = "java",
    private readonly jarPath: string = ""
  ) {}

  async start(): Promise<void> {
    const args = this.jarPath
      ? ["-jar", this.jarPath, "repl", "--ui", "kernel"]
      : [
          "-cp",
          this.resolveClasspath(),
          "org.mvel3.runner.MvelRunner",
          "repl",
          "--ui",
          "kernel",
        ];

    this.process = spawn(this.javaCommand, args, {
      stdio: ["pipe", "pipe", "pipe"],
    });

    if (!this.process.stdout) {
      throw new Error("Failed to open kernel stdout");
    }

    this.reader = createInterface({ input: this.process.stdout });
    this.reader.on("line", (line: string) => this.handleLine(line));

    this.process.on("exit", () => {
      this.cleanup();
    });
  }

  setNotificationHandler(handler: NotificationHandler): void {
    this.onNotification = handler;
  }

  async execute(code: string): Promise<ExecuteResult> {
    return (await this.send("execute", { code })) as ExecuteResult;
  }

  async variables(): Promise<{ variables: VariableInfo[] }> {
    return (await this.send("variables", {})) as { variables: VariableInfo[] };
  }

  async contextCreate(name: string): Promise<{ name: string }> {
    return (await this.send("contextCreate", { name })) as { name: string };
  }

  async contextSwitch(name: string): Promise<{ name: string }> {
    return (await this.send("contextSwitch", { name })) as { name: string };
  }

  async contextList(): Promise<{
    contexts: { name: string; active: boolean }[];
  }> {
    return (await this.send("contextList", {})) as {
      contexts: { name: string; active: boolean }[];
    };
  }

  async loadFile(path: string): Promise<{ loaded: number; errors: string[] }> {
    return (await this.send("loadFile", { path })) as {
      loaded: number;
      errors: string[];
    };
  }

  async shutdown(): Promise<void> {
    await this.send("shutdown", {});
    this.cleanup();
  }

  isRunning(): boolean {
    return this.process !== null && this.process.exitCode === null;
  }

  private send(
    method: string,
    params: Record<string, unknown>
  ): Promise<unknown> {
    return new Promise((resolve, reject) => {
      if (!this.process?.stdin) {
        reject(new Error("Kernel not started"));
        return;
      }

      const id = this.nextId++;
      this.pending.set(id, { resolve, reject });

      const request: JsonRpcRequest = {
        jsonrpc: "2.0",
        id,
        method,
        params,
      };

      this.process.stdin.write(JSON.stringify(request) + "\n");
    });
  }

  private handleLine(line: string): void {
    let message: JsonRpcResponse & { method?: string; params?: unknown };
    try {
      message = JSON.parse(line);
    } catch {
      return;
    }

    if ("id" in message && message.id !== undefined) {
      const handler = this.pending.get(message.id);
      if (handler) {
        this.pending.delete(message.id);
        if (message.error) {
          handler.reject(
            new Error(`${message.error.code}: ${message.error.message}`)
          );
        } else {
          handler.resolve(message.result);
        }
      }
    } else if (message.method && this.onNotification) {
      this.onNotification(
        message.method,
        message.params as Record<string, unknown>
      );
    }
  }

  private cleanup(): void {
    this.reader?.close();
    this.reader = null;
    if (this.process) {
      this.process.kill();
      this.process = null;
    }
    for (const [, handler] of this.pending) {
      handler.reject(new Error("Kernel terminated"));
    }
    this.pending.clear();
  }

  private resolveClasspath(): string {
    return "target/classes:target/dependency/*";
  }
}
