/*
 * Blockbench helpers for tuning gun hand bones (hand_right / hand_left), Blockbench 5.2 desktop.
 * See tools/blockbench/README.md. Load once per Blockbench start: paste into the Blockbench developer console
 * (Help > Developer > Open Dev Tools, Console), or evaluate it through the Blockbench MCP plugin (risky_eval; that tool
 * rejects comments, so strip them first, e.g. with tools/blockbench/strip_comments.py).
 *
 *   tgOpen(gun, texture)   opens assets/techguns/geo/item/<gun>.geo.json as a Bedrock model, applies the gun texture
 *                          (path below assets/techguns/, from techguns/gun_display/<gun>.json "texture") and a hand
 *                          preview texture on the hand cubes (skin colour, dark band and face = hand end, blue face =
 *                          shoulder end), frames the gun
 *   tgAlignHands()         a hand cube dragged on its own leaves its bone behind (the game only reads the bone): moves
 *                          each hand bone to where its cube shows the hand, keeping the look; returns what it moved
 *   tgExport(gun)          writes the open project to geo/item/<gun>.geo.json and art/<gun>.bbmodel; run
 *                          `python tools/geo_tidy.py <gun>` afterwards
 *   tgFirstPerson(gun, eye) saves and loads a camera preset at the in-game first-person eye (from /tgdebug eyepos)
 *   tgAddObj(obj, bone, rotY) adds an OBJ (models/obj/<obj>) as a locked, non-exported reference mesh under a bone
 *                          (grenade launcher: tgAddObj('grenadelauncher.obj', 'mesh_frame', 90) and
 *                          tgAddObj('grenadelauncher_1.obj', 'mesh_drum', 90))
 * Also installs a selection hook: selecting a hand bone (or its cube) selects both, so a drag moves them together.
 */
(() => {
	const fs = require('fs');
	const BASE = 'F:\\Techguns3Work\\Techguns3\\';
	const ASSETS = BASE + 'src\\main\\resources\\assets\\techguns\\';
	const isHand = g => g && g.name && g.name.startsWith('hand_');
	const rect = uv => [Math.min(uv[0], uv[2]), Math.min(uv[1], uv[3]), Math.abs(uv[2] - uv[0]), Math.abs(uv[3] - uv[1])];

	function handTexture(cubes) {
		let W = Project.texture_width, H = Project.texture_height;
		for (const cube of cubes) for (const f of Object.values(cube.faces)) {
			const [u, v, w, h] = rect(f.uv);
			W = Math.max(W, Math.ceil((u + w) / 16) * 16);
			H = Math.max(H, Math.ceil((v + h) / 16) * 16);
		}
		const c = document.createElement('canvas');
		c.width = W;
		c.height = H;
		const x = c.getContext('2d');
		for (const cube of cubes) {
			for (const k of ['north', 'east', 'south', 'west']) {
				const [u, v, w, h] = rect(cube.faces[k].uv);
				x.fillStyle = '#c99272'; x.fillRect(u, v, w, h);
				x.fillStyle = '#a8765a'; x.fillRect(u, v, 1, h);
				x.fillStyle = '#7a4a30'; const band = Math.max(2, Math.round(h / 6)); x.fillRect(u, v + h - band, w, band);
			}
			let [u, v, w, h] = rect(cube.faces.up.uv);
			x.fillStyle = '#3a6fd0'; x.fillRect(u, v, w, h);
			[u, v, w, h] = rect(cube.faces.down.uv);
			x.fillStyle = '#7a4a30'; x.fillRect(u, v, w, h);
		}
		const tex = new Texture({name: 'hand_preview.png'}).fromDataURL(c.toDataURL()).add(false);
		tex.uv_width = W;
		tex.uv_height = H;
		return tex;
	}

	window.tgOpen = (gun, texture) => {
		const p = ASSETS + 'geo\\item\\' + gun + '.geo.json';
		loadModelFile({path: p, name: gun + '.geo.json', content: fs.readFileSync(p, 'utf8')});
		// the Bedrock format draws one texture for all cubes; per-texture UV sizes let the hand texture be larger
		Format.single_texture = false;
		Format.per_texture_uv_size = true;
		const gt = new Texture().fromPath(ASSETS + texture.split('/').join('\\')).add(false);
		gt.uv_width = Project.texture_width;
		gt.uv_height = Project.texture_height;
		const cubes = Group.all.filter(isHand).flatMap(g => g.children.filter(e => e instanceof Cube));
		const hand = handTexture(cubes);
		Cube.all.forEach(e => e.applyTexture(cubes.includes(e) ? hand : gt, true));
		gt.select();
		const root = Group.all.find(g => g.name === 'root');
		root.select();
		BarItems.focus_on_selection.click(new MouseEvent('click'));
		unselectAllElements();
		const grip = Group.all.find(g => g.name === 'hand_right');
		if (grip) {
			grip.select();
			updateSelection();
		}
		Canvas.updateAll();
		return {project: Project.name, hands: Group.all.filter(isHand).map(g => [g.name, g.origin, g.rotation])};
	};

	window.tgAlignHands = () => {
		const fixed = [];
		for (const g of Group.all.filter(isHand)) {
			const c = g.children.find(e => e instanceof Cube);
			if (!c) continue;
			const p = new THREE.Vector3(...g.origin);
			const end = new THREE.Vector3((c.from[0] + c.to[0]) / 2, c.from[1], (c.from[2] + c.to[2]) / 2);
			if (end.distanceTo(p) < 0.01) continue;
			// where the cube's hand end is drawn: rotated with the bone about the old pivot
			const q = new THREE.Quaternion();
			g.mesh.getWorldQuaternion(q);
			const pq = new THREE.Quaternion();
			g.parent.mesh.getWorldQuaternion(pq);
			const vis = end.clone().sub(p).applyQuaternion(q.premultiply(pq.invert())).add(p);
			const r = v => Math.round(v * 10000) / 10000;
			const np = [r(vis.x), r(vis.y), r(vis.z)];
			const w = c.to[0] - c.from[0], h = c.to[1] - c.from[1], d = c.to[2] - c.from[2];
			// Blockbench 5 undo only restores bone transforms listed under groups
			Undo.initEdit({elements: [c], groups: [g]});
			g.origin = np.slice();
			c.from = [np[0] - w / 2, np[1], np[2] - d / 2];
			c.to = [np[0] + w / 2, np[1] + h, np[2] + d / 2];
			c.origin = np.slice();
			Canvas.updateAll();
			Undo.finishEdit('Move ' + g.name + ' pivot to its preview cube');
			fixed.push([g.name, p.toArray(), np]);
		}
		return fixed;
	};

	window.tgExport = gun => {
		if (Project.name !== gun + '.geo') return 'wrong project ' + Project.name;
		const geo = ASSETS + 'geo\\item\\' + gun + '.geo.json';
		fs.writeFileSync(geo, Codecs.bedrock.compile());
		const bb = BASE + 'art\\' + gun + '.bbmodel';
		fs.writeFileSync(bb, Codecs.project.compile({compressed: false}));
		Project.save_path = bb;
		Project.export_path = geo;
		Project.saved = true;
		return Group.all.filter(isHand).map(g => [g.name, g.origin, g.rotation]);
	};

	window.tgFirstPerson = (gun, eye) => {
		const id = 'tg_fp_' + gun;
		const list = JSON.parse(localStorage.getItem('camera_presets') || '[]').filter(p => p.id !== id);
		const preset = {name: 'First person: ' + gun, id, projection: 'perspective', position: eye,
			target: [eye[0], eye[1], eye[2] - 50], fov: 70};
		list.push(preset);
		localStorage.setItem('camera_presets', JSON.stringify(list));
		const p = ModelProject.all.find(p => p.name === gun + '.geo');
		if (p) {
			p.select();
			Preview.selected.loadAnglePreset(preset);
		}
		return preset.name;
	};

	window.tgAddObj = (objFile, groupName, rotY) => {
		const txt = fs.readFileSync(ASSETS + 'models\\obj\\' + objFile, 'utf8');
		const V = [], T = [], F = [];
		for (const line of txt.split(/\r?\n/)) {
			const p = line.trim().split(/\s+/);
			if (p[0] === 'v') V.push(p.slice(1, 4).map(Number));
			else if (p[0] === 'vt') T.push(p.slice(1, 3).map(Number));
			else if (p[0] === 'f') F.push(p.slice(1).map(s => s.split('/').map(n => parseInt(n) - 1)));
		}
		// OBJ units are blocks (16 geo pixels), turned like the display file's mesh rotation
		const a = rotY * Math.PI / 180, ca = Math.cos(a), sa = Math.sin(a);
		const group = Group.all.find(g => g.name === groupName);
		const gun = Texture.all.find(t => t.name !== 'hand_preview.png');
		const W = Project.texture_width, H = Project.texture_height;
		Format.meshes = true;
		const mesh = new Mesh({name: groupName + '_ref', vertices: {}, origin: group.origin.slice()});
		const keys = V.map(v => mesh.addVertices([(v[0] * ca + v[2] * sa) * 16, v[1] * 16, (-v[0] * sa + v[2] * ca) * 16])[0]);
		for (const f of F) {
			const vk = f.map(c => keys[c[0]]);
			const uv = {};
			f.forEach((c, i) => {
				const t = T[c[1]] || [0, 0];
				uv[vk[i]] = [t[0] * W, (1 - t[1]) * H];
			});
			mesh.addFaces(new MeshFace(mesh, {vertices: vk, uv, texture: gun ? gun.uuid : null}));
		}
		mesh.export = false;
		mesh.locked = true;
		mesh.addTo(group).init();
		Canvas.updateAll();
		return {name: mesh.name, verts: V.length, faces: F.length};
	};

	// Blockbench 5.2 moves only selected elements: a hand bone selected alone does not take its cube along
	if (window.__tgHandSelect) Blockbench.removeListener('update_selection', window.__tgHandSelect);
	let busy = false;
	window.__tgHandSelect = () => {
		if (busy) return;
		busy = true;
		try {
			let g = Group.first_selected;
			if (!isHand(g)) {
				const cube = selected.find(e => e instanceof Cube && e.parent instanceof Group && isHand(e.parent));
				if (cube) {
					g = cube.parent;
					g.select();
				}
			}
			if (isHand(g)) {
				g.children.filter(c => c instanceof Cube && !c.selected).forEach(c => c.selectLow());
				updateSelection();
			}
		} finally {
			busy = false;
		}
	};
	Blockbench.on('update_selection', window.__tgHandSelect);
	return 'gun hand helpers loaded';
})();
