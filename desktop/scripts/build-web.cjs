const fs = require('fs');
const path = require('path');
const { execSync } = require('child_process');

const desktopDir = path.resolve(__dirname, '..');
const repoRoot = path.resolve(desktopDir, '..');
const webDir = path.join(repoRoot, 'web');
const webDistDir = path.join(webDir, 'dist');
const webNodeModules = path.join(webDir, 'node_modules');
const targetDistDir = path.join(desktopDir, 'app-dist');

function run(cmd, cwd) {
  console.log(`> ${cmd} (in ${cwd})`);
  execSync(cmd, { cwd, stdio: 'inherit' });
}

if (!fs.existsSync(webNodeModules)) {
  run('npm install', webDir);
}

run('npm run build', webDir);

if (!fs.existsSync(webDistDir)) {
  throw new Error(`Expected built web assets at ${webDistDir}`);
}

fs.rmSync(targetDistDir, { recursive: true, force: true });
fs.cpSync(webDistDir, targetDistDir, { recursive: true });
console.log(`Copied offline web bundle to ${targetDistDir}`);
