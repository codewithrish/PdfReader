const fs = require("node:fs");

config.plugins.push({
    apply(compiler) {
        compiler.hooks.thisCompilation.tap("OneAppPdfWorker", (compilation) => {
            compilation.hooks.processAssets.tap({
                name: "OneAppPdfWorker",
                stage: compiler.webpack.Compilation.PROCESS_ASSETS_STAGE_ADDITIONAL,
            }, () => {
                const path = require.resolve("pdfjs-dist/legacy/build/pdf.worker.min.mjs");
                compilation.emitAsset("pdf.worker.mjs", new compiler.webpack.sources.RawSource(fs.readFileSync(path)));
            });
        });
    },
});
