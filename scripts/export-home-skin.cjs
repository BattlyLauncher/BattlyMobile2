// Run node scripts/export-home-skin.cjs after updating the bundled skinview3d.
// Ship only the upper-body Three.js geometry to Android, not a WebView in Home.
const { SkinObject } = require('../app_pojavlauncher/src/main/assets/skinview3d/skinview3d.bundle.js');

function part(joint) {
  const faces = [joint.position.toArray()];
  joint.traverse(mesh => {
    if (!mesh.isMesh) return;
    const {position, uv} = mesh.geometry.attributes;
    // Three corners define the affine transform of an orthographically projected quad.
    for (let i = 0; i < position.count; i += 4) {
      const corners = [i, i+1, i+2].flatMap(index => joint.position.clone()
        .fromBufferAttribute(position, index).applyMatrix4(mesh.matrixWorld)
        .sub(joint.position).toArray());
      faces.push([...corners, uv.getX(i)*64, (1-uv.getY(i))*64,
        uv.getX(i+3)*64, (1-uv.getY(i+3))*64]);
    }
  });
  if (faces.length !== 13) throw Error('Unexpected mesh: ' + joint.name);
  return '[\n  ' + faces.map(row => JSON.stringify(row)).join(',\n  ') + '\n]';
}

const skin = new SkinObject();
skin.updateMatrixWorld(true);
const parts = [skin.body, skin.head, skin.rightArm, skin.leftArm].map(part);
skin.modelType = 'slim';
skin.updateMatrixWorld(true);
parts.push(part(skin.rightArm), part(skin.leftArm));
console.log('[\n' + parts.join(',\n') + '\n]');
